"""Render the measured result tables and 320 dpi figures. Run after collecting raw data."""
from pathlib import Path
import json, math, textwrap, csv
import numpy as np
import pandas as pd
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
here=Path(__file__).resolve().parents[1]; raw=here/'raw'; figs=here/'figures';figs.mkdir(exist_ok=True)
plt.rcParams.update({'font.family':'DejaVu Sans','font.size':10,'axes.spines.top':False,'axes.spines.right':False,'figure.facecolor':'white','axes.facecolor':'white','text.color':'black','axes.labelcolor':'black','savefig.dpi':320})
ink='#245a77';grey='#858585';accent='#ab6335'
def read(n):return pd.read_csv(raw/(n+'.csv'))
def save(fig,n):
    fig.tight_layout();fig.savefig(figs/(n+'.png'),bbox_inches='tight',facecolor='white');plt.close(fig)
def fmt(x,n=2):return f'{x:.{n}f}'.replace('.',',') if pd.notna(x) else '—'
def spread(x,n=2):return fmt(np.mean(x),n)+' ± '+fmt(np.std(x,ddof=1),n) if len(x)>1 else fmt(np.mean(x),n)
def table(headers,rows):
    return '\n'.join(['| '+' | '.join(headers)+' |','|'+'|'.join('---' for _ in headers)+'|']+['| '+' | '.join(map(str,row))+' |' for row in rows])
def pic(n,caption):return f'![{caption}](figures/{n}.png)\n\n*{caption}*'
def write(name,title,parts):(here/(name+'.md')).write_text('# '+title+'\n\n'+'\n\n'.join(parts)+'\n',encoding='utf8')
def pipe():
    fig,ax=plt.subplots(figsize=(10,3.1));ax.axis('off')
    for y,label,items in [(.72,'Học thích ứng',['Hồ sơ và quan sát','Cập nhật ước lượng','Chọn câu hoặc hoạt động','Đối chiếu với chuẩn']),(.25,'Trợ giảng',['Câu hỏi và quyền đọc','Truy hồi học liệu','Sinh và kiểm dẫn nguồn','Đo trên tập TEST'])]:
        ax.text(.01,y+.15,label,fontweight='bold',transform=ax.transAxes)
        for i,t in enumerate(items):
            x=.135+.245*i;ax.text(x,y,t,ha='center',va='center',fontsize=9,transform=ax.transAxes,bbox=dict(boxstyle='round,pad=.45',fc='white',ec=ink))
            if i<3:ax.annotate('',xy=(x+.145,y),xytext=(x+.09,y),xycoords='axes fraction',arrowprops=dict(arrowstyle='->',color='black'))
    save(fig,'00-quy-trinh')
def cat():
    df=read('cat'); names={'IDEAL':'1PL','GUESSING':'Đoán mò','MISLABELED':'Sai độ khó','BOTH':'Kết hợp'}
    rows=[]
    for (n,k,sc),g in df.groupby(['n','length','scenario']):
        a=g[g.method=='Bayes'].set_index('seed');b=g[g.method=='Staircase'].set_index('seed')
        rows.append([n,k,names[sc],spread(a.rmse,1),spread(b.rmse,1),spread(a.rmse-b.rmse,1),fmt(a.exact.mean(),1)+' / '+fmt(b.exact.mean(),1),fmt(a.coverage.mean(),1)])
    fig,axes=plt.subplots(1,2,figsize=(10,3.6),sharey=True)
    for ax,k in zip(axes,[4,5]):
        for i,(m,col) in enumerate([('Bayes',ink),('Staircase',grey)]):
            g=df[(df.length==k)&(df.n==120)&(df.method==m)].groupby('scenario').rmse.agg(['mean','std']).reindex(names)
            ax.bar(np.arange(4)+(i-.5)*.35,g['mean'],.35,color=col,yerr=g['std'],capsize=2,label=m)
        ax.set_xticks(range(4),names.values(),rotation=12);ax.set_title(f'{k} câu / kỹ năng')
    axes[0].set_ylabel('RMSE (điểm năng lực)');axes[1].legend(frameon=False);save(fig,'01-cat')
    write('01-cat','So sánh trắc nghiệm thích ứng Bayes và Staircase',[
    'Mục tiêu là ước lượng sai số của hai cách chọn câu khi biết năng lực thật của người học mô phỏng. Cùng một ngân hàng 48 câu, mỗi bậc A1–C2 có tám câu. Mỗi phương pháp nhận cùng năng lực, độ khó thật và seed phản hồi cho từng người. Hai phương pháp có thể chọn câu khác nhau và tiêu thụ số ngẫu nhiên theo thứ tự khác nhau.',
    'Dùng trực tiếp CatSimulation, ngân hàng tổng hợp và bốn kịch bản của dịch vụ kiểm chứng Admin. Bayes dùng lưới 300–2060, bước 8, prior Gaussian 950 ± 300 và lựa chọn theo phương sai hậu nghiệm kỳ vọng. Staircase tăng hoặc giảm một bậc sau mỗi đáp án. Mỗi kỹ năng có 4 hoặc 5 câu, tương ứng độ dài bài đầu vào hoặc cuối kỳ. Ở mỗi cấu hình chạy 40 và 120 người trên từng seed 107, 211, 307, 401, 503. Đây là ngân hàng đại diện cho một kỹ năng. Các cỡ mẫu dùng lại seed nên có chồng lặp. Không cộng các hàng thành số người độc lập.',
    'Năng lực thật lấy mẫu từ Gaussian 950 ± 300 điểm, chặn trong [300, 2060]. Phân bố sinh phù hợp với prior của Bayes và có thể tạo lợi thế cho phương pháp này. Trong điều kiện 1PL, đáp án được lấy mẫu từ xác suất đúng p của mô hình. Kịch bản đoán mò dùng 0,25 + 0,75p. Kịch bản sai độ khó cộng nhiễu Gaussian có độ lệch chuẩn 75 điểm. Kịch bản kết hợp áp dụng cả hai. Giữ nguyên prior, ngân hàng và ngưỡng trong tất cả các lần chạy.',
    'Bảng ghi trung bình ± độ lệch chuẩn mẫu qua năm seed. Δ là RMSE Bayes trừ Staircase. Hai tỷ lệ đúng bậc theo thứ tự Bayes / Staircase. Độ phủ là tỷ lệ năng lực thật nằm trong EAP ± 1,645 SD. MAE, tỷ lệ lệch tối đa một bậc và p95 thời gian chọn câu từng lần chạy có trong dữ liệu thô.',
    table(['N/seed','Số câu','Kịch bản','RMSE Bayes','RMSE Staircase','Δ ghép cặp','Đúng bậc (%)','Độ phủ Bayes (%)'],rows),pic('01-cat','Hình 1. Sai số ước lượng tại N = 120 mỗi seed. Thanh sai số biểu thị một độ lệch chuẩn giữa seed.'),
    'Ở bài năm câu, N = 120, Bayes giảm RMSE từ 204,38 xuống 147,38 điểm trong điều kiện 1PL. Khi đồng thời có đoán mò và sai nhãn, hai giá trị là 245,86 và 231,92. Hiệu quả phụ thuộc mức phù hợp giữa mô hình trả lời và mô hình ước lượng. Độ chính xác gán bậc trong mô phỏng còn cần đối chiếu với bài đánh giá độc lập trên học viên.',
    '[Dữ liệu từng cấu hình](raw/cat.csv) · [Mã tái lập](reproduce/AdaptiveBenchTest.java)'])
def predictive():
    df=read('prediction');tune=read('tuning');rows=[]
    for (task,m),g in df.groupby(['task','method']):
        rows.append([task,m,int(g.n.iloc[0]),spread(g.rmse,3),spread(g.logloss,3) if task=='Elo' else '—',spread(g.auc,3) if task=='Elo' else '—',spread(g.accuracy*100,1) if task=='Elo' else spread(g.mae,2)])
    fig,axes=plt.subplots(1,3,figsize=(11.3,3.9))
    labels={'Elo-default':'Elo mặc định','Elo-tuned':'Elo đã chọn','StudentMean':'TB theo người','ItemMean':'TB theo câu',
            'Kalman-default':'Kalman mặc định','Kalman-tuned':'Kalman đã chọn','Last':'Điểm gần nhất','EWMA':'EWMA'}
    for ax,task,y,lab,title in zip(axes,['Elo','PRONUNCIATION','SPEAKING'],['logloss','rmse','rmse'],
                                  ['Log-loss','RMSE (điểm)','RMSE (điểm)'],['Đáp án','Điểm phát âm','Điểm nói']):
        g=df[df.task==task].groupby('method')[y].agg(['mean','std'])
        ax.bar(range(len(g)),g['mean'],yerr=g['std'],capsize=3,color=[ink if 'tuned' in x else grey for x in g.index])
        ax.set_xticks(range(len(g)),[labels[x] for x in g.index],rotation=25,ha='right')
        ax.set_ylabel(lab);ax.set_title(title)
    save(fig,'02-du-bao')
    t=tune.loc[tune.groupby('model').validation_loss.idxmin()]
    write('02-elo-kalman','Dự đoán đáp án và điểm kỹ năng',[
    'Thí nghiệm so sánh dự đoán trước khi thấy đáp án hoặc điểm kế tiếp. Dùng EloEvaluation và KalmanEvaluation của mô-đun Admin, cùng các đường cơ sở chạy trên chính chuỗi quan sát đó.',
    'Elo dùng 64 người và 80 câu cho mỗi seed. Năng lực và độ khó được rút đều trong [750, 1500]. Xác suất sinh đáp án bằng 0,10 + 0,86 / (1 + exp((độ khó − năng lực − 40 sin(t/1150))/185)). Cả hai mức CEFR ban đầu để trống. Đường cơ sở dùng tỷ lệ đúng có làm trơn theo người hoặc theo câu. Mỗi chuỗi có 8.000 đáp án, 6.400 lượt đầu để tích lũy trạng thái và 1.600 lượt sau để chấm dự đoán tuần tự.',
    'Với Kalman, mỗi kỹ năng có 48 người, 80 ngày, mỗi ngày một điểm. Trạng thái thật khởi tạo đều 30–80, mỗi ngày đổi 0,1 + 1,9Z rồi chặn 10–95, với Z chuẩn tắc. Điểm đo thêm nhiễu chuẩn SD 10 ở phát âm hoặc 12 ở luyện nói, chặn 0–100. Chấm 16 ngày cuối, 768 dự đoán/kỹ năng/seed. So sánh với điểm gần nhất và trung bình trượt mũ α = 0,2. Hai kỹ năng dùng cùng seed nên không gộp như hai mẫu độc lập.',
    'Seed 71 dùng riêng cho dò lưới. Trên năm quần thể mới sinh từ seed 107, 211, 307, 401, 503, giữ nguyên tham số đã chọn. Dự đoán được ghi trước khi cập nhật bằng nhãn hiện tại. Cả đường cơ sở và mô hình đều có cùng lịch sử tại thời điểm dự đoán. Tham số chọn trên tập phát triển được ghi dưới đây.',
    table(['Mô hình','α hoặc Q','β (Elo)','Hàm mất mát tập phát triển'],[[r.model,fmt(r.alpha_or_q),fmt(r.beta),fmt(r.validation_loss,4)] for r in t.itertuples()]),
    table(['Bài toán','Phương pháp','N/seed','RMSE','Log-loss','AUC','Đúng (%) Elo / MAE điểm'],rows),pic('02-du-bao','Hình 2. Sai số dự đoán trên dữ liệu độc lập. Thanh sai số biểu thị SD giữa năm seed.'),
    'Elo đã chọn đạt log-loss khoảng 0,567, thấp hơn cả hai đường cơ sở (khoảng 0,63). Với Kalman, EWMA có RMSE trung bình thấp hơn một chút ở phát âm, còn Kalman đã chọn có RMSE thấp hơn một chút ở luyện nói. Cả hai bộ làm trơn dự đoán tốt hơn điểm gần nhất trên quá trình sinh này. Chênh lệch nhỏ giữa Kalman và EWMA chưa đủ để chọn một phương pháp cho mọi kỹ năng.',
    '[Tập phát triển](raw/tuning.csv) · [Kết quả tập đánh giá](raw/prediction.csv)'])
def memory():
    d=read('fsrs-events');f=read('fsrs-final')
    d['brier']=(d.p-d.recalled)**2;d['brier90']=(.9-d.recalled)**2
    rows=[]
    for m,g in f.groupby('method'):
        a=g.groupby('seed').mean(numeric_only=True);v=d[d.method==m].groupby('seed').mean(numeric_only=True)
        rows.append([m,len(g),len(d[d.method==m]),spread(a.reviews),spread(a.day90_probability*100),spread(v.recalled*100),spread(v.brier,3),spread(v.brier90,3)])
    g=d[d.method=='FSRS'].copy();g['bin']=pd.cut(g.p,[0,.5,.7,.8,.9,1],include_lowest=True)
    bins=g.groupby('bin',observed=True).agg(n=('p','size'),pred=('p','mean'),obs=('recalled','mean'))
    fig,ax=plt.subplots(figsize=(5.8,4));ax.plot([0,1],[0,1],'--',color=grey,label='Hiệu chuẩn lý tưởng');ax.scatter(bins.pred,bins.obs,color=ink,s=50);ax.set(xlim=(0,1.01),ylim=(0,1.01),xlabel='Xác suất FSRS dự đoán',ylabel='Tỷ lệ nhớ quan sát');ax.legend(frameon=False);save(fig,'03-hieu-chuan')
    write('03-fsrs','Hiệu chuẩn xác suất nhớ và lịch ôn FSRS-5',[
    'Theo dõi 150 thẻ/seed trong 90 ngày, tổng cộng 750 cặp thẻ qua năm seed. Hai lịch bắt đầu bằng cùng một lần học GOOD, cùng độ bền tiềm ẩn và cùng chuỗi biến ngẫu nhiên theo thứ tự ôn. FSRS dùng 19 trọng số mặc định, retention 0,90 và giới hạn 3.650 ngày. Đối chứng ôn đều bảy ngày. Mỗi lần ôn thành công ghi GOOD, thất bại ghi AGAIN.',
    'Cơ chế sinh nhãn độc lập với FSRS. Thời gian bán rã H ban đầu phân bố đều từ 5 đến 20 ngày. Sau khoảng d ngày, xác suất nhớ thật bằng 2^(−d/H). Nếu nhớ, H tăng 1,45 lần và tối đa 150 ngày. Nếu quên, H giảm còn 0,88H và tối thiểu 4 ngày. Lượt ôn cuối trước ngày 90 xác định xác suất truy hồi tại ngày 90. Đây là kỳ vọng tính từ trạng thái mô phỏng. Số lần ôn của hai lịch có thể khác nhau.',
    'Brier là trung bình (p − y)², càng nhỏ càng tốt. Tại mỗi lần ôn của cả hai lịch, so dự đoán FSRS với xác suất hằng 0,90 trên đúng cùng nhãn. Không dùng tập đánh giá để khớp trọng số. Bảng ghi trung bình ± SD giữa seed.',
    table(['Lịch','Thẻ','Lượt ôn','Lượt/thẻ','P nhớ ngày 90 (%)','Nhớ lúc ôn (%)','Brier FSRS','Brier hằng'],rows),
    table(['Khoảng dự báo (FSRS)','N lượt','Dự báo TB','Tỷ lệ nhớ'],[[str(idx),int(x.n),fmt(x.pred,3),fmt(x.obs,3)] for idx,x in bins.iterrows()]),pic('03-hieu-chuan','Hình 3. Hiệu chuẩn tại các thời điểm lịch FSRS chọn. Mỗi điểm là một khoảng dự báo có dữ liệu.'),
    'FSRS dùng trung bình 7,43 lượt ôn/thẻ, so với 12 lượt của lịch cố định. Xác suất nhớ ngày 90 tương ứng là 73,53% và 90,82%. Không thể quy chênh lệch này riêng cho việc chọn ngày vì số lần ôn cũng thay đổi. Lấy mẫu đúng ngày đến hạn làm dự đoán tập trung quanh mục tiêu 0,90, do đó hình hiệu chuẩn chỉ bao quát một phần thang xác suất.',
    '[Dữ liệu theo lượt ôn](raw/fsrs-events.csv) · [Kết quả tại ngày 90](raw/fsrs-final.csv)'])
def planning():
    d=read('planning');rows=[]
    for (budget,m),g in d.groupby(['budget','method']):
        rows.append([budget,m,len(g),fmt(g.topweak.mean()*100),fmt(g.goalhit.mean()*100),fmt(g.roadweak.mean()*100),int((g.minutes>g.budget).sum())])
    fig,axes=plt.subplots(1,2,figsize=(9,3.9))
    for m,color in [('Personal',ink),('Neutral',grey)]:
        g=d[d.method==m].groupby('budget').goalhit.mean()*100;axes[0].plot(g.index,g,'o-',color=color,label='Cá nhân hóa' if m=='Personal' else 'Trung tính')
    axes[0].set(xlabel='Ngân sách (phút)',ylabel='Có kỹ năng mục tiêu (%)',xticks=[5,10,20],ylim=(0,105));axes[0].legend(frameon=False)
    changes=read('performance-change')
    for k,label,col in [('rise','Điểm tăng',ink),('fall','Điểm giảm',accent),('stable','Điểm giữ nguyên',grey)]:
        g=changes[changes.series==k];axes[1].plot(g.day,g.speaking_need,color=col,label=label)
    axes[1].axhline(.45,color='black',ls='--',lw=.9,label='Nhu cầu đọc');axes[1].legend(frameon=False,fontsize=8);axes[1].set(xlabel='Ngày quan sát',ylabel='Mức cần luyện nói')
    save(fig,'04-ca-nhan-hoa')
    table2=[]
    for name,g in changes.groupby('series'):
        switched=g[g['first']!=g.iloc[0]['first']]
        table2.append([name,fmt(g.iloc[0].speaking_mastery),fmt(g.iloc[-1].speaking_mastery),g.iloc[0]['first'],g.iloc[-1]['first'],int(switched.day.min()) if len(switched) else '—'])
    write('04-roadmap-recommendation','Sự thay đổi của lộ trình và kế hoạch cá nhân',[
    'Thiết kế bắt cặp gồm sáu bậc CEFR, bốn kỹ năng ban đầu cần củng cố, bốn kỹ năng mục tiêu và ba ngân sách (5, 10, 20 phút). Mỗi tổ hợp có hai thời điểm, tổng cộng 576 tình huống cho mỗi phương pháp. Tại thời điểm sau, chuyển kỹ năng yếu sang kỹ năng kế tiếp và tăng một bậc CEFR trong giới hạn C2. Bốn hoạt động đều dài năm phút, cùng xác suất đúng 0,85. Không có nhiệm vụ khẩn cấp. Đây là thiết kế tất định, các tổ hợp lặp lại không dùng để ước lượng sai số chọn mẫu.',
    'Cùng một RecommendationScorer chọn hoạt động cho cả hai phương pháp. Nhánh cá nhân hóa dùng nhu cầu 0,85 ở kỹ năng yếu, 0,30 ở kỹ năng còn lại và đánh dấu mục tiêu theo hồ sơ. Nhánh trung tính dùng nhu cầu 0,50 và bỏ cờ mục tiêu. So sánh lộ trình dùng RoadmapRecommender với quy tắc đối chứng giữ bậc đầu và luôn ưu tiên ngữ pháp. Điểm cuối là kỹ năng đầu tiên khớp nhu cầu, độ phủ mục tiêu và vi phạm thời lượng. Các chỉ số này đo mức đáp ứng đầu vào của quy tắc.',
    table(['Phút','Phương pháp','Tình huống','Ưu tiên đúng kỹ năng yếu (%)','Có mục tiêu (%)','Trọng tâm lộ trình đúng (%)','Vượt phút'],rows),
    'Thí nghiệm thứ hai giữ nguyên ứng viên và ngân sách năm phút. Điểm luyện nói hằng ngày bằng 90, 20 hoặc 30. Bắt đầu với mastery 30, 80 hoặc 30 tương ứng và phương sai 100. Dùng Kalman với Q=1, R=144, sau đó dùng CandidateSupport để tính nhu cầu và RecommendationScorer để chọn giữa luyện nói và đọc. Nhu cầu đọc cố định 0,45. Mỗi chuỗi có 12 quan sát và một trạng thái đầu.',
    table(['Chuỗi','Mastery đầu','Mastery cuối','Ưu tiên đầu','Ưu tiên cuối','Ngày đổi lần đầu'],table2),pic('04-ca-nhan-hoa','Hình 4. Độ phủ mục tiêu theo ngân sách và phản ứng sau chuỗi điểm kỹ năng.'),
    'Cá nhân hóa đổi hoạt động đầu khi kỹ năng yếu thay đổi và đổi ưu tiên khi chuỗi điểm mới làm nhu cầu luyện nói vượt qua hoặc xuống dưới nhu cầu đọc. Trong thiết kế bốn hoạt động, ngân sách 20 phút cho phép cả hai phương pháp bao phủ đủ mục tiêu. Hiệu quả giáo dục và tính phù hợp sư phạm cần đánh giá độc lập. Thí nghiệm khảo sát quy tắc chọn bậc/trọng tâm và xếp hoạt động, chưa đo toàn bộ quá trình dựng nội dung từng tuần.',
    '[So sánh theo hồ sơ](raw/planning.csv) · [Chuỗi quan sát sau thay đổi](raw/performance-change.csv)'])
def ahp():
    d=read('ahp');rows=[]
    for (s,n),g in d.groupby(['sigma','judges']):
        rows.append([fmt(s),n,' / '.join(fmt(g[a].mean(),3) for a in ['need','goal','roadmap','deadline']),spread(g.cr,3),f'{g.accepted.sum()}/5',spread(g.l1,3)])
    fig,ax=plt.subplots(figsize=(6.6,3.8))
    for n,col in [(1,grey),(5,ink)]:
        g=d[d.judges==n].groupby('sigma').cr.agg(['mean','std']);ax.errorbar(g.index,g['mean'],yerr=g['std'],marker='o',capsize=3,color=col,label=f'{n} bộ so sánh')
    ax.axhline(.1,color='black',ls='--',label='Ngưỡng CR = 0,10');ax.legend(frameon=False);ax.set(xlabel='Độ lệch chuẩn nhiễu log-tỷ số',ylabel='Tỷ số nhất quán CR');save(fig,'05-ahp')
    write('05-ahp','Trọng số AHP và tính nhất quán',[
    'Đối chứng giải tích dùng trọng số nhu cầu, mục tiêu, lộ trình và hạn chót bằng (0,4, 0,3, 0,2, 0,1). Tạo ma trận aᵢⱼ = wᵢ/wⱼ. Trong các điều kiện nhiễu, nhân tỷ số với exp(σZ), chặn vào [1/9, 9], giữ đường chéo bằng 1 và cặp đối xứng nghịch đảo. σ nhận 0, 0,25, 0,60, 1,20. Mỗi seed sinh năm ma trận. So sánh ma trận thứ nhất với kết quả gộp cả năm bằng chính Ahp.compute. Không có người chấm thật hoặc bước điều chỉnh theo kết quả.',
    'Khi có nhiều ma trận, lấy trung bình nhân cho từng phần tử. Ước lượng trọng số bằng véc-tơ riêng chính chuẩn hóa. Tính CR = ((λmax−4)/3)/0,90. Đạt khi CR < 0,10. Sai số L1 bằng tổng độ lệch tuyệt đối của bốn trọng số so với đối chứng. Bảng ghi trung bình và SD giữa năm seed. Mỗi dòng có năm kết quả gộp hoặc đơn.',
    table(['σ','Số ma trận','Bốn trọng số trung bình','CR','Đạt','Sai số L1'],rows),pic('05-ahp','Hình 5. Tỷ số nhất quán theo mức nhiễu và số ma trận so sánh.'),
    'Khi σ bằng 0, phương pháp khôi phục đúng trọng số tham chiếu đến sai số làm tròn. Kết quả khi tăng nhiễu cho thấy CR và độ lệch trọng số đo hai đặc tính khác nhau. Một ma trận vượt qua ngưỡng CR vẫn có thể lệch khỏi trọng số tham chiếu. Các trọng số này chỉ thuộc thí nghiệm tổng hợp.',
    '[Ma trận sinh theo seed và hàm tính](reproduce/AdaptiveBenchTest.java) · [Kết quả AHP](raw/ahp.csv)'])
if __name__=='__main__':
    pipe();cat();predictive();memory();ahp()
    if (raw/'performance-change.csv').exists():planning()
