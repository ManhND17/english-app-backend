package com.example.english_app.service.speaking;

import java.io.*;
import javax.sound.sampled.*;
import java.util.*;
import java.nio.file.*;
import com.example.english_app.entity.speaking.SpeakingTurn;
import com.example.english_app.entity.enums.SpeakerRole;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class SpeechBenchTest {
    final Path out=Path.of(System.getProperty("bench.out"));
    final ObjectMapper json=new ObjectMapper();
    @Test void acoustic()throws Exception{
        var rows=new ArrayList<String>();rows.add("hz,pause_ms,seed,noise_std,pitch_hz,pauses,duration,wpm");
        var svc=new AudioMetricsService();
        for(int rate:new int[]{110,180,270})for(int pause:new int[]{0,200,400,600})
        for(int seed:new int[]{107,211,307})for(double noise:new double[]{0,.035}){
            int fs=16000;int frames=2*fs;byte[] bytes=new byte[frames*2];var rng=new Random(seed);
            for(int i=0;i<frames;i++){double t=i/(double)fs;
                double s=(t>=.6 && t<.6+pause/1000.0?0:.4*Math.sin(2*Math.PI*rate*t))+noise*rng.nextGaussian();
                short x=(short)(32767*Math.clamp(s,-1,1));bytes[2*i]=(byte)x;bytes[2*i+1]=(byte)(x>>8);}
            var buf=new ByteArrayOutputStream();
            AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(bytes),new AudioFormat(fs,16,1,true,false),frames),AudioFileFormat.Type.WAVE,buf);
            var m=svc.analyze(buf.toByteArray(),"Um I like coffee uh",null);
            @SuppressWarnings("unchecked") var contour=(List<Map<String,Double>>)m.get("pitchContour");
            var freq=contour.stream().map(p->p.get("hz")).sorted().toList();
            rows.add(String.join(",",String.valueOf(rate),String.valueOf(pause),String.valueOf(seed),String.valueOf(noise),String.valueOf(freq.isEmpty()?Double.NaN:freq.get(freq.size()/2)),m.get("pauseCount").toString(),m.get("durationSeconds").toString(),m.get("wpm").toString()));
        }Files.write(out.resolve("acoustic.csv"),rows);
    }
    @Test void localFeedback()throws Exception{
        var client=new SpeakingAiClient(new SpeakingJson(json));
        for(var setting:Map.of("provider","openai","baseUrl","http://127.0.0.1:58946/v1","apiKey","local-test","model","Qwen2.5-0.5B-Instruct-Q4_K_M").entrySet())
            ReflectionTestUtils.setField(client,setting.getKey(),setting.getValue());
        String[][] cases={{"Could I have a cup of tea please?","Request a drink","1"},{"What time is the train?","Request a drink","0"},{"I would like to buy a ticket.","Ask to buy a ticket","1"},{"It is raining.","Ask to buy a ticket","0"},{"How much is this jacket?","Ask the price of clothing","1"},{"I like museums.","Ask the price of clothing","0"},{"She works here.","Describe where someone works","1"},{"She work here.","Describe where someone works","1"},{"Where is the library?","Ask for directions","1"},{"I had lunch at home.","Ask for directions","0"},{"I visited Paris yesterday.","Describe a past trip","1"},{"I visit Paris yesterday.","Describe a past trip","1"}};
        var rows=json.createArrayNode();int id=0;
        for(var item:cases){id++;
            var turn=SpeakingTurn.builder().id(1L).speaker(SpeakerRole.STUDENT).transcriptText(item[0]).build();
            var scenario=json.createObjectNode().put("goal",item[1]).put("cefr","A2");
            for(String task:List.of("goal","turn")){
                var row=rows.addObject().put("id",id).put("task",task).put("text",item[0]).put("goal",item[1]).put("expected_goal",Integer.parseInt(item[2])).put("injected_grammar",id==8||id==12);
                long begin=System.nanoTime();
                try{JsonNode result=task.equals("goal")?client.evaluateGoals(scenario,List.of(turn)):client.evaluateTurn(turn,"A2");
                    row.set("validated",result);
                }catch(Exception ex){row.put("rejected",ex.getClass().getSimpleName());}
                row.put("ms",(System.nanoTime()-begin)/1_000_000);
                json.writerWithDefaultPrettyPrinter().writeValue(out.resolve("speaking-feedback.json").toFile(),rows);
            }
        }
    }
}
