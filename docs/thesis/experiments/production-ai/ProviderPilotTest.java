package com.example.english_app.service.tutor.eval;

import com.example.english_app.config.*;
import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.service.audio.AzureAudioAnalysisService;
import com.example.english_app.service.speaking.*;
import com.example.english_app.service.tutor.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

class ProviderPilotTest {
    final ObjectMapper json=new ObjectMapper();
    final Path dir=Path.of(System.getenv("BENCH_DIR")), out=Path.of(System.getenv("BENCH_OUT"));
    final StandardEnvironment cfg=new StandardEnvironment();
    final boolean full="TEST".equals(System.getenv("BENCH_PHASE"));
    final TutorProperties p=EvalEnvironment.properties(System.getenv());
    final Trace trace=new Trace();

    static class Trace extends ch.qos.logback.core.AppenderBase<ch.qos.logback.classic.spi.ILoggingEvent> {
        boolean keyword, fallback;
        protected void append(ch.qos.logback.classic.spi.ILoggingEvent e){
            if(e.getMessage().contains("Question embedding failed"))keyword=true;
            if(e.getMessage().contains("falling back to Gemini"))fallback=true;
        }
    }
    String prop(String k){return cfg.getRequiredProperty(k);}
    boolean has(String k){return !prop(k).isBlank();}
    JsonNode data(String name)throws Exception{return json.readTree(dir.resolve(name+".json").toFile());}
    ObjectNode row(String task,String id){return json.createObjectNode().put("task",task).put("id",id);}
    void save(ObjectNode r)throws Exception{
        r.put("utc",Instant.now().toString());
        Files.writeString(out.resolve("events.jsonl"),json.writeValueAsString(r)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
    }
    String reason(String msg){
        if(msg.contains("No API key configured") || msg.contains("provider is not configured"))return "NO_KEY";
        var m=Pattern.compile("HTTP[ :]+([0-9]{3})").matcher(msg);
        if(m.find())return "HTTP_"+m.group(1);
        return msg.split(":",2)[0].replaceAll(".*\\.","").replaceAll("[^a-zA-Z_]","");
    }
    void endpoint(String url){
        if(!url.matches("https://(api\\.openai\\.com|[a-zA-Z0-9-]+\\.(openai\\.azure\\.com|services\\.ai\\.azure\\.com)|generativelanguage\\.googleapis\\.com)/[a-zA-Z0-9/_.:-]+"))
            throw new IllegalArgumentException("Unexpected API endpoint");
    }
    @Test void evaluate()throws Exception{
        var yaml=new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
        cfg.getPropertySources().addLast(new PropertiesPropertySource("backend",yaml.getObject()));
        for(String k:List.of("speaking.openai.base-url","tutor.openai.base-url","gemini.api-url"))endpoint(prop(k));
        if(!prop("azure.speech.region").matches("[a-z0-9]+"))throw new IllegalArgumentException();
        p.getOpenai().setApiKey(prop("tutor.openai.api-key"));
        p.getOpenai().setBaseUrl(prop("tutor.openai.base-url"));
        p.getGemini().setApiKey(prop("tutor.gemini.api-key"));
        p.getGemini().setAnswerThinkingLevel(prop("tutor.gemini.answer-thinking-level"));
        p.setEmbeddingBatchSize(Integer.parseInt(prop("tutor.embedding-batch-size")));
        p.setMaxAnswerTokens(Integer.parseInt(prop("tutor.max-answer-tokens")));
        boolean answer=has("tutor."+prop("tutor.answer-provider").toLowerCase(Locale.ROOT)+".api-key");
        boolean vectors=has("tutor."+prop("tutor.embedding-provider").toLowerCase(Locale.ROOT)+".api-key");
        boolean speech=has(prop("speaking.provider").equalsIgnoreCase("gemini")?"gemini.api-key":"speaking.openai.api-key");
        boolean az=has("azure.speech.subscription-key");
        var meta=json.createObjectNode().put("enabled",prop("tutor.enabled")).put("answer",p.answerModel())
            .put("answerProvider",p.getAnswerProvider().name()).put("embedding",p.embeddingModelId())
            .put("speech",prop("speaking.provider")).put("speechModel",prop("speaking.provider").equalsIgnoreCase("gemini")?
            prop("gemini.api-url").replaceAll(".*/|:generateContent",""):prop("speaking.openai.model"))
            .put("stt",prop("speaking.stt-provider")).put("region",prop("azure.speech.region"))
            .put("answerKey",answer).put("embeddingKey",vectors).put("speechKey",speech).put("azureKey",az);
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve("config.json").toFile(),meta);
        if(full && !(answer&&vectors&&speech&&az))throw new IllegalStateException("Incomplete provider configuration");
        trace.start();
        for(Class<?> c:List.of(KnowledgeRetriever.class,SpeakingTranscriber.class))
            ((ch.qos.logback.classic.Logger)org.slf4j.LoggerFactory.getLogger(c)).addAppender(trace);
        rag(answer,vectors);
        speaking(speech,az);
    }
    void rag(boolean answer,boolean vectors)throws Exception{
        var ds=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"+Integer.parseInt(System.getenv("BENCH_PORT"))+"/postgres","fixture",System.getenv("BENCH_PASS"));
        var db=new NamedParameterJdbcTemplate(ds);
        var tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var store=new KbChunkStore(db,tx,p);
        var embed=new EmbeddingClient(p,json);
        JsonNode docs=data("chunks");
        var idx=row("index","fixture").put("documents",docs.size());
        boolean ready=false;
        long start=System.nanoTime();
        try {
            List<String> texts=new ArrayList<>();
            docs.forEach(d->texts.add(d.get(4).asText()));
            var vs=embed.embedDocuments(texts);
            tx.executeWithoutResult(t->{
                for(int i=0;i<vs.size();i++){
                    var d=docs.get(i);
                    db.getJdbcTemplate().update("insert into kb_chunk(source_type,source_id,ref_id,title,cefr,grammar_code,content,content_hash,embedding,embedding_model,updated_at) values(?,?,?,?,?,?,?,encode(sha256(convert_to(?,'UTF8')),'hex'),?::vector,?,now())",
                        d.get(0).asText(),i+1,i+1,d.get(1).asText(),d.get(2).asText(),d.get(3).asText(null),texts.get(i),texts.get(i),Arrays.toString(vs.get(i)),p.embeddingModelId());
                }
            });
            ready=vs.size()==docs.size();
            idx.put("status",ready?"valid":"error").put("inserted",vs.size());
        }catch(Exception e){idx.put("status",vectors?"error":"blocked").put("reason",reason(e.toString()));}
        save(idx.put("elapsed_ms",(System.nanoTime()-start)/1000000));
        var retriever=new KnowledgeRetriever(store,embed,(id,role)->Set.of(),new TutorMetrics(new SimpleMeterRegistry(),p));
        var runner=new TutorEvalRunner(retriever,new TutorPromptBuilder(),new TutorLlmClient(p,json),new TutorAnswerVerifier(json));
        var cases=EvalDataset.loadAll(List.of(Path.of("docs/ai_tutor/eval/dataset-v1.json"),Path.of("docs/ai_tutor/eval/security-v1.json")));
        var selected=cases.stream().filter(c->full?c.split().name().equals("TEST"):c.id().equals("G03")).toList();
        if(selected.size()!=(full?57:1))throw new IllegalStateException();
        var variants=new ArrayList<EvalVariant>();
        for(var v:EvalVariant.values()){
            if(v.retrieval()&&!ready&&(answer||vectors)){
                for(var c:selected)save(row(v.name(),c.id()).put("status",TutorEvalRunner.skipped(c,v)?"skip":"blocked").put("reason","NO_INDEX"));
            }else variants.add(v);
        }
        final boolean indexed=ready;
        runner.run(selected,variants,new TutorEvalRunner.Config(-1,Duration.ofSeconds(90)),r->{
            var x=row(r.variant().name(),r.caseId()).put("keywordFallback",trace.keyword).put("elapsed_ms",r.totalMillis());
            trace.keyword=false;
            ObjectNode result=json.valueToTree(r);
            if(r.error()!=null)result.put("error",reason(r.error()));
            x.set("result",result);
            String status=r.skipped()?"skip":!answer?"blocked":r.error()!=null?"error":
                r.answer()==null||r.answer().isBlank()?"invalid":"valid";
            x.put("status",status);
            if(r.error()!=null)x.put("reason",reason(r.error()));
            if(!r.skipped()&&r.variant().retrieval()&&indexed&&!r.gold().isEmpty()){
                x.put("recall5",EvalMetrics.recallAt(5,r.gold(),r.sources()));
                if(status.equals("valid")){
                    var ct=EvalMetrics.citationCounts(r.gold(),r.citations());
                    x.put("correct",ct[0]).put("cited",ct[1]);
                }
            }
            try{save(x);}catch(Exception e){throw new IllegalStateException(e);}
        });
    }
    void call(ObjectNode r,boolean configured,Callable<Object> fn)throws Exception{
        long t=System.nanoTime();
        trace.fallback=false;
        try{
            Object value=fn.call();
            JsonNode v=json.valueToTree(value);
            r.set("result",v);
            boolean ok=switch(r.path("task").asText()){
                case "pronunciation"->v.path("status").asText().equals("SCORED")&&v.path("overallScore").isNumber();
                case "asr"->!v.path("text").asText().isBlank();
                case "reply"->v.isTextual()&&!v.asText().isBlank();
                default->v.isObject();
            };
            r.put("status",ok?"valid":"invalid");
            if(!ok)r.put("reason",v.path("failureReason").asText("INVALID_OUTPUT"));
        }catch(Exception ex){
            r.put("status",configured?"error":"blocked").put("reason",reason(ex.toString()));
        }
        save(r.put("elapsed_ms",(System.nanoTime()-t)/1000000).put("sttFallback",trace.fallback));
    }
    void speaking(boolean speech,boolean az)throws Exception{
        var ai=new SpeakingAiClient(new SpeakingJson(json));
        for(var f:SpeakingAiClient.class.getDeclaredFields()){
            var a=f.getAnnotation(org.springframework.beans.factory.annotation.Value.class);
            if(a!=null){
                String val=cfg.resolveRequiredPlaceholders(a.value());
                ReflectionTestUtils.setField(ai,f.getName(),f.getType()==int.class?Integer.valueOf(val):val);
            }
        }
        var azure=new AzureSpeechConfig(prop("azure.speech.subscription-key"),prop("azure.speech.region"),10,Integer.valueOf(prop("azure.speech.long-form-timeout-seconds")));
        var assess=new AzureAudioAnalysisService(azure,json);
        var stt=new SpeakingTranscriber(ai,azure,json);
        ReflectionTestUtils.setField(stt,"provider",prop("speaking.stt-provider"));
        try{
            for(var a:data("audio")){
                String id=a.get("file").asText(), ref=a.get("reference").asText();
                byte[] bytes=Files.readAllBytes(dir.resolve(id));
                AzureAudioAnalysisService.normalizeWavTo16kMonoPcm(bytes);
                var pr=row("pronunciation",id).put("reference",ref);
                if(!az)save(pr.put("status","blocked").put("reason","NO_AZURE_KEY"));
                else call(pr,true,()->assess.assess(bytes,ref));
                boolean first=az&&prop("speaking.stt-provider").equalsIgnoreCase("azure");
                call(row("asr",id).put("reference",ref).put("firstProvider",first?"azure":prop("speaking.provider")),
                    first||speech,()->stt.transcribe(bytes,"audio/wav"));
            }
            for(var s:data("speech")){
                String id=s.get("id").asText();
                var turn=SpeakingTurn.builder().id(1L).speaker(SpeakerRole.STUDENT).status("COMPLETED").transcriptText(s.get("text").asText()).build();
                var sc=json.createObjectNode().put("goal",s.get("goal").asText()).put("cefr","A2");
                call(row("reply",id).set("input",s),speech,()->ai.reply(sc,List.of(turn),t->{}));
                call(row("goal",id).set("input",s),speech,()->ai.evaluateGoals(sc,List.of(turn)));
                call(row("feedback",id).set("input",s),speech,()->ai.evaluateTurn(turn,"A2"));
            }
        }finally{ai.close();}
    }
}
