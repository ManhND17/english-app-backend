package com.example.english_app.service.assessment.cat;

import com.example.english_app.config.*;
import com.example.english_app.entity.enums.*;
import com.example.english_app.service.adaptive.evaluation.*;
import com.example.english_app.service.adaptive.model.Fsrs;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.*;
import com.example.english_app.service.adaptive.recommendation.*;
import com.example.english_app.service.assessment.RoadmapRecommender;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.io.*;
import java.time.*;
import java.util.*;

class AdaptiveBenchTest {
    final Path out=Path.of(System.getProperty("bench.out"));
    final List<Double> anchors=List.of(800.,950.,1100.,1250.,1400.,1550.);
    final ObjectMapper json=new ObjectMapper();
    final LocalDateTime epoch=LocalDate.of(2020,1,1).atStartOfDay();
    final int[] seeds={107,211,307,401,503};
    void csv(String name,String header,List<String> rows)throws Exception{
        Files.createDirectories(out);
        Files.writeString(out.resolve(name+".csv"),header+"\n"+String.join("\n",rows)+"\n");
    }
    String row(Object... cells){return String.join(",",Arrays.stream(cells).map(String::valueOf).toList());}
    @Test void cat()throws Exception{
        var rows=new ArrayList<String>();
        var model=new BayesCat(300,2060,8,950,300);
        var bank=CatSimulationService.syntheticBank(anchors);
        for(int seed:seeds)for(int n:new int[]{40,120})for(int length:new int[]{4,5})
            for(var scenario:CatSimulationService.SCENARIOS){
                var result=CatSimulation.run(bank,length,n,seed,scenario,model,950,300,anchors,1);
                for(String method:List.of("Bayes","Staircase")){
                    var m=method.equals("Bayes")?result.bayes():result.staircase();
                    rows.add(row(seed,n,length,scenario.key(),method,m.mae(),m.rmse(),m.cefrExactPct(),m.cefrWithinOnePct(),m.coverage90Pct(),m.p95SelectionMs()));
                }
            }
        csv("cat","seed,n,length,scenario,method,mae,rmse,exact,adjacent,coverage,p95ms",rows);
    }
    List<EloAnswer> answers(int seed){
        Random r=new Random(seed); double[] theta=r.doubles(64,750,1500).toArray(),diff=r.doubles(80,750,1500).toArray();
        List<EloAnswer> rows=new ArrayList<>();
        for(int t=0;t<8000;t++){
            int u=r.nextInt(64),i=r.nextInt(80);
            double prob=0.10+0.86/(1+Math.exp((diff[i]-theta[u]-40*Math.sin(t/1150.))/185));
            rows.add(new EloAnswer(u,i,"READING",null,null,null,r.nextDouble()<prob,epoch.plusMinutes(t)));
        }return rows;
    }
    List<SkillScore> scores(int seed,String skill){
        Random r=new Random(seed);double[] mu=r.doubles(48,30,80).toArray();
        List<SkillScore> rows=new ArrayList<>();
        for(int day=0;day<80;day++)for(int u=0;u<48;u++){
            mu[u]=Math.clamp(mu[u]+0.1+1.9*r.nextGaussian(),10,95);
            double z=Math.clamp(mu[u]+(skill.equals("SPEAKING")?12:10)*r.nextGaussian(),0,100);
            rows.add(new SkillScore(u,skill,z,epoch.plusDays(day).plusMinutes(u)));
        }return rows;
    }
    @Test void prediction()throws Exception{
        var tune=new ArrayList<String>(); var results=new ArrayList<String>();
        var dev=answers(71);double best=Double.MAX_VALUE;var chosen=new EloEvaluation.Params(174,.05,87,.05);
        for(double a:new double[]{87,120,150,174,200,250})for(double b:new double[]{0,.02,.05,.1}){
            var p=new EloEvaluation.Params(a,b,a/2,b);var m=EloEvaluation.evaluate(dev,6400,p,anchors);
            tune.add(row("Elo",a,b,m.logLoss()));
            if(m.logLoss()<best){best=m.logLoss();chosen=p;}
        }
        for(int seed:seeds){
            var test=answers(seed); for(String name:List.of("Elo-tuned","Elo-default","ItemMean","StudentMean")){
                var m=switch(name){case "Elo-tuned"->EloEvaluation.evaluate(test,6400,chosen,anchors);case "Elo-default"->EloEvaluation.evaluate(test,6400,new EloEvaluation.Params(174,.05,87,.05),anchors);case "ItemMean"->EloEvaluation.itemMean(test,6400);default->EloEvaluation.studentMean(test,6400);};
                results.add(row("Elo",seed,name,m.answers(),m.logLoss(),m.rmse(),m.auc(),m.accuracy(),""));
            }
        }
        for(String skill:List.of("PRONUNCIATION","SPEAKING")){
            var train=scores(71,skill);var cut=epoch.plusDays(64);double qBest=1;best=Double.MAX_VALUE;
            double noise=skill.equals("SPEAKING")?144:100;
            for(double q:new double[]{0,.25,.5,1,2,4,8}){
                var m=KalmanEvaluation.kalman(train,cut,q,noise,400);tune.add(row(skill,q,"",m.rmse()));
                if(m.rmse()<best){best=m.rmse();qBest=q;}
            }
            for(int seed:seeds){var test=scores(seed,skill);
                for(String name:List.of("Kalman-tuned","Kalman-default","EWMA","Last")){
                    var m=switch(name){case "EWMA"->KalmanEvaluation.movingAverage(test,cut);case "Last"->KalmanEvaluation.lastScore(test,cut);default->KalmanEvaluation.kalman(test,cut,name.endsWith("tuned")?qBest:1,noise,400);};
                    results.add(row(skill,seed,name,m.scores(),"",m.rmse(),"","",m.mae()));
                }
            }
        }
        csv("tuning","model,alpha_or_q,beta,validation_loss",tune);
        csv("prediction","task,seed,method,n,logloss,rmse,auc,accuracy,mae",results);
    }
    @Test void memory()throws Exception{
        var events=new ArrayList<String>();var finals=new ArrayList<String>();
        var props=new AdaptiveFsrsProperties();var fs=new Fsrs(props.getWeights(),.9,3650);
        for(int seed:seeds)for(int card=0;card<150;card++){
            long pair=seed*100003L+card;
            for(String policy:List.of("FSRS","Fixed7")){
                var r=new Random(pair);double half=5+15*r.nextDouble();int day=0,reps=0;
                var state=fs.review(Fsrs.Card.NEW,3,epoch);
                while(true){
                    int gap=policy.equals("FSRS")?fs.intervalDays(state.stability()):7;
                    if(day+gap>=90)break;
                    day+=gap;var now=epoch.plusDays(day);double p=fs.retrievability(state,now);
                    double truth=Math.pow(.5,gap/half);boolean ok=r.nextDouble()<truth;
                    events.add(row(seed,card,policy,day,gap,p,truth,ok?1:0));
                    state=fs.review(state,ok?3:1,now);
                    half=ok?Math.min(150,half*1.45):Math.max(4,half*.88);reps++;
                }
                finals.add(row(seed,card,policy,reps,Math.pow(.5,(90-day)/half)));
            }
        }
        csv("fsrs-events","seed,card,method,day,gap,p,probability_dgp,recalled",events);
        csv("fsrs-final","seed,card,method,reviews,day90_probability",finals);
    }
    @Test void planning()throws Exception{
        var data=new ArrayList<String>();var scorer=new RecommendationScorer(new AdaptiveRecommendationProperties());
        var skills=List.of(LearnerSkill.GRAMMAR,LearnerSkill.READING,LearnerSkill.LISTENING,LearnerSkill.SPEAKING);
        var types=List.of(TodayPlanItemType.SKILL_EXERCISE,TodayPlanItemType.ROADMAP_MODULE,TodayPlanItemType.SKILL_EXERCISE,TodayPlanItemType.SPEAKING);
        for(var level:CefrLevel.values())for(int weak=0;weak<4;weak++)for(int goal=0;goal<4;goal++)for(int budget:new int[]{5,10,20})for(int phase:new int[]{0,1}){
            int gap=(weak+phase)%4;
            var after=CefrLevel.values()[Math.clamp(level.ordinal()+(phase==1?1:0),0,5)];
            var road=RoadmapRecommender.recommend(level,after,List.of(skills.get(gap)),List.of(skills.get(goal)),budget);
            for(boolean tailored:List.of(false,true)){
                var candidates=new ArrayList<TodayPlanCandidate>();
                for(int i=0;i<4;i++){var target=json.createObjectNode().put("id",i+1);
                    var f=new RecommendationFeatures(tailored?(i==gap?.85:.30):.5,1,.85,null,tailored&&i==goal,false,null);
                    candidates.add(new TodayPlanCandidate(types.get(i),"A"+i,skills.get(i),target,json.createObjectNode().put("route","practice"+i),RecommendationReasonCode.WEAK_SKILL,target,null,5,0,1,target,f,null));
                }
                var selected=scorer.select(candidates,budget);
                var selectedSkills=selected.stream().map(c->c.skill().name()).toList();
                var focus=tailored?road.focusSkills():List.of(skills.get(0));
                var first=selected.getFirst().skill();
                data.add(row(level,weak,goal,budget,phase,tailored?"Personal":"Neutral",skills.get(gap),first,
                    String.join("+",selectedSkills),selected.size()*5,first==skills.get(gap)?1:0,selectedSkills.contains(skills.get(goal).name())?1:0,
                    focus.getFirst()==skills.get(gap)?1:0,tailored?road.targetCefr():level,road.rule(),String.join("+",focus.stream().map(Enum::name).toList())));
            }
        }
        csv("planning","level,initial_weak,goal,budget,phase,method,current_weak,first,selection,minutes,topweak,goalhit,roadweak,target,adaptive_rule,focus",data);
    }
    @Test void ahp()throws Exception{
        var rows=new ArrayList<String>();double[] w={.4,.3,.2,.1};
        for(int seed:seeds)for(double noise:new double[]{0,.25,.6,1.2}){
            var rng=new Random(seed);var judges=new ArrayList<double[][]>();
            for(int j=0;j<5;j++){
                double[][] a=new double[4][4];for(int i=0;i<4;i++){a[i][i]=1;
                    for(int k=i+1;k<4;k++){a[i][k]=Math.clamp(w[i]/w[k]*Math.exp(noise*rng.nextGaussian()),1./9,9);a[k][i]=1/a[i][k];}}
                judges.add(a);
            }
            for(int count:new int[]{1,5}){var m=Ahp.compute(judges.subList(0,count),4);double err=0;
                for(int i=0;i<4;i++)err+=Math.abs(m.weights()[i]-w[i]);
                rows.add(row(seed,noise,count,m.weights()[0],m.weights()[1],m.weights()[2],m.weights()[3],m.consistencyRatio(),m.consistent()?1:0,err));
            }
        }csv("ahp","seed,sigma,judges,need,goal,roadmap,deadline,cr,accepted,l1",rows);
    }
}
