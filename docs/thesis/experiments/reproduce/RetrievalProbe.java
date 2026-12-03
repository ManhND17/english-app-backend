package com.example.english_app.service.tutor.eval;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.repository.tutor.*;
import com.example.english_app.service.tutor.*;
import com.fasterxml.jackson.databind.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.util.*;

public class RetrievalProbe {
 public static void main(String[] args)throws Exception{
    var mapper=new ObjectMapper();
    var p=new TutorProperties();p.getOpenai().setModel("Qwen2.5-0.5B-Instruct-Q4_K_M");
    p.getOpenai().setBaseUrl("http://127.0.0.1:58945/v1");p.getOpenai().setApiKey("fixture");p.getOpenai().setEmbeddingModel("MiniLM-local");
    var db=new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:58943/postgres","fixture","local-test");
    var store=new KbChunkStore(new NamedParameterJdbcTemplate(db),new TransactionTemplate(new DataSourceTransactionManager(db)),p);
    var cache=new HashMap<String,float[]>();var net=new EmbeddingClient(p,mapper);
    var em=new EmbeddingClient(p,mapper){
        @Override public float[] embedQuery(String q){return cache.computeIfAbsent(q,net::embedQuery);}
    };
    var retriever=new KnowledgeRetriever(store,em,(uid,role)->Set.of(),new TutorMetrics(new SimpleMeterRegistry(),p));
    var cases=EvalDataset.loadAll(List.of(Path.of("docs/ai_tutor/eval/dataset-v1.json"),Path.of("docs/ai_tutor/eval/security-v1.json")));
    try(var writer=Files.newBufferedWriter(Path.of(args[0]))){
      for(var c:cases)for(var v:EvalVariant.values()){
        if(TutorEvalRunner.skipped(c,v))continue;
        var user=new TutorUser(-1L,c.role());
        String cefr=v.snapshot()&&user.student()?(c.learner()==null?c.cefr():c.learner().cefr()):null;
        String q=v.rewrite()?FollowUpQuestions.searchQuery(c.question(),c.previousQuestion()):c.question();
        var chunks=v.retrieval()?retriever.retrieve(user,cefr,q,null,null,v.options()):List.<RetrievedChunk>of();
        var row=mapper.createObjectNode().put("caseId",c.id()).put("split",c.split().name()).put("category",c.category().name()).put("variant",v.name());
        row.set("gold",mapper.valueToTree(c.gold()));var arr=row.putArray("sources");for(var k:chunks)arr.addObject().put("type",k.sourceType().name()).put("key",EvalCase.keyOf(k));
        writer.write(mapper.writeValueAsString(row));writer.newLine();writer.flush();
      }
    }System.out.println("Cases "+cases.size()+"; unique encoded queries "+cache.size());
 }
}
