package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.service.adaptive.model.Kalman;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ChangeBenchTest {
    @Test void observedPerformance()throws Exception{
        var rows=new ArrayList<String>();rows.add("series,day,score,speaking_mastery,confidence,speaking_need,reading_need,first");
        var scorer=new RecommendationScorer(new AdaptiveRecommendationProperties());
        var json=new ObjectMapper();var start=LocalDateTime.of(2020,1,1,0,0);
        for(String series:List.of("rise","fall","stable")){
            var initial=series.equals("fall")?80:30;
            var est=new Kalman.Estimate(initial,100);
            for(int d=0;d<=12;d++){
                int score=series.equals("rise")?90:series.equals("fall")?20:initial;
                if(d>0)est=Kalman.update(Kalman.predict(est,1,1),score,144);
                double c=Math.clamp(1-est.variance()/400,0,1);
                var states=List.of(LearnerSkillState.builder().skill(LearnerSkill.SPEAKING).mastery(BigDecimal.valueOf(est.mean())).confidence(BigDecimal.valueOf(c)).build(),
                    LearnerSkillState.builder().skill(LearnerSkill.READING).mastery(BigDecimal.valueOf(55)).confidence(BigDecimal.ONE).build());
                var now=start.plusDays(d);
                var ctx=new TodayPlanContext(1L,now.toLocalDate(),now,null,null,null,states,null,null);
                var candidates=new ArrayList<TodayPlanCandidate>();
                for(var state:states){
                    var skill=state.getSkill();var target=json.createObjectNode().put("id",skill.ordinal()+1);
                    candidates.add(new TodayPlanCandidate(TodayPlanItemType.SKILL_EXERCISE,skill.name(),skill,target,json.createObjectNode().put("route",skill.name()),RecommendationReasonCode.WEAK_SKILL,target,null,5,0,1,target,CandidateSupport.skillNeed(ctx,skill,false,null,null),null));
                }
                rows.add(String.join(",",series,""+d,d==0?"":""+score,""+est.mean(),""+c,""+scorer.breakdown(candidates.get(0)).need(),""+scorer.breakdown(candidates.get(1)).need(),scorer.select(candidates,5).getFirst().skill().name()));
            }
        }Files.write(Path.of(System.getProperty("bench.out"),"performance-change.csv"),rows);
    }
}
