package com.example.english_app.service.onboarding;
import com.example.english_app.config.*;
import com.example.english_app.entity.enums.*;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.service.adaptive.model.Fsrs;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.time.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
class WeeklyAndMemoryTest{
    Path out=Path.of(System.getProperty("bench.out"));
    RoadmapModule mod(String type,long id,CefrLevel level){
        return RoadmapModule.builder().type(type).moduleKey(type+id).title(type).cefrLevel(level.name()).itemCount(1).contentVersion("synthetic").contentItemIds(List.of(id)).build();
    }
    @Test void curriculum()throws Exception{
        var parser=mock(GoalSurveyParser.class);var topics=mock(TopicRepository.class);var lib=mock(RoadmapContentSnapshotService.class);var grams=mock(GrammarPointRepository.class);
        var service=new RoadmapGenerationService(parser,topics,lib,new AdaptiveRoadmapProperties(),grams,null,new ObjectMapper());
        var topic=new Topic();topic.setId((short)1);topic.setNameVi("Chủ đề thử");topic.setNameEn("Topic");
        var gp=new GrammarPoint();gp.setId((short)1);
        when(topics.findForRoadmap(any(),any(),any())).thenReturn(List.of(topic));
        when(grams.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(any())).thenReturn(List.of(gp));
        when(lib.vocabularyModule(any(),any())).thenAnswer(i->Optional.of(mod("VOCABULARY",1,i.getArgument(1))));
        when(lib.speakingModule(any(),any())).thenAnswer(i->Optional.of(mod("SPEAKING",2,i.getArgument(1))));
        when(lib.readingModule(any(),any(),any(),anyInt())).thenAnswer(i->Optional.of(mod("READING",3,i.getArgument(1))));
        when(lib.listeningModule(any(),any(),any(),anyInt())).thenAnswer(i->Optional.of(mod("LISTENING",4,i.getArgument(1))));
        when(lib.grammarModule(any(),any(),any(),anyInt())).thenAnswer(i->Optional.of(mod("GRAMMAR",5,i.getArgument(1))));
        when(lib.ipaModuleGroups(any())).thenAnswer(i->List.of(new RoadmapContentSnapshotService.IpaModuleGroup("vowels",List.of(mod("IPA_PRONUNCIATION",6,i.getArgument(0))))));
        var rows=new ArrayList<String>();rows.add("level,goal,focus,minutes,method,weeks,target,modules,focus_present");
        for(var level:CefrLevel.values())for(var goal:LearningGoal.values())for(var focus:List.of(LearnerSkill.SPEAKING,LearnerSkill.READING,LearnerSkill.LISTENING,LearnerSkill.GRAMMAR))
        for(int mins:new int[]{5,20})for(boolean personalized:List.of(false,true)){
            when(parser.parse("fixture")).thenReturn(new GoalSurveyParser.ParsedGoalSurvey(personalized?goal:LearningGoal.GENERAL,List.of(TopicCategory.WORK),personalized?List.of(focus):List.of(),mins));
            var result=service.generateRoadmap(level,"fixture");
            var mods=result.getMilestones().stream().flatMap(w->w.getModules().stream()).map(RoadmapModule::getType).toList();
            rows.add(String.join(",",level.name(),goal.name(),focus.name(),""+mins,personalized?"Personal":"Neutral",""+result.getTotalWeeks(),result.getTargetCefrLevel(),String.join("+",mods),mods.contains(focus.name())?"1":"0"));
        }Files.write(out.resolve("weekly.csv"),rows);
    }
    @Test void matchedBudget()throws Exception{
        var cfg=new AdaptiveFsrsProperties();var fs=new Fsrs(cfg.getWeights(),.9,3650);
        var start=LocalDateTime.of(2020,1,1,0,0);var rows=new ArrayList<String>();rows.add("seed,card,method,reviews,last_day,prob90");
        var probes=new ArrayList<String>();probes.add("seed,card,delay,p,truth,observed");
        for(int seed:new int[]{107,211,307,401,503})for(int card=0;card<150;card++){
            long pair=seed*100003L+card;
            for(String method:List.of("FSRS-cap7","Fixed12")){
                var rng=new Random(pair);double half=5+15*rng.nextDouble();var state=fs.review(Fsrs.Card.NEW,3,start);int day=0,k=0;
                while(k<7){
                    int gap=method.equals("Fixed12")?12:fs.intervalDays(state.stability());if(day+gap>=90)break;
                    day+=gap;double truth=Math.pow(.5,gap/half);boolean ok=rng.nextDouble()<truth;
                    half=ok?Math.min(150,half*1.45):Math.max(4,half*.88);
                    state=fs.review(state,ok?3:1,start.plusDays(day));k++;
                }
                rows.add(seed+","+card+","+method+","+k+","+day+","+Math.pow(.5,(90-day)/half));
                if(method.equals("FSRS-cap7")){
                    var probe=new Random(pair+99991);
                    for(int delay:new int[]{1,3,7,14,30,60}){
                        double truth=Math.pow(.5,delay/half),p=fs.retrievability(state,start.plusDays(day+delay));
                        probes.add(seed+","+card+","+delay+","+p+","+truth+","+(probe.nextDouble()<truth?1:0));
                    }
                }
            }
        }Files.write(out.resolve("fsrs-budget.csv"),rows);Files.write(out.resolve("fsrs-probes.csv"),probes);
    }
}
