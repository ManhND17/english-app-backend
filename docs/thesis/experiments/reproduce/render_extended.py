"""Summarize original experiment outputs. No model calls or spreadsheet re-entry."""
import json
from collections import Counter
import numpy as np
import pandas as pd
import matplotlib.pyplot as plt
from render import here, raw, save, read, table, fmt, spread, pic, write, ink, grey
from journal import records


def section(file, heading, parts):
    path = here / file
    text = path.read_text(encoding="utf8").split("\n## " + heading)[0].rstrip()
    path.write_text(text + "\n\n## " + heading + "\n\n" + "\n\n".join(parts) + "\n", encoding="utf8")


def predictive_sensitivity():
    d=read("ewma-independent")
    rows=[]
    for skill,g in d.groupby("skill"):
        diff=g.kalman_rmse-g.ewma_rmse
        rows.append(["Luyện nói" if skill=="SPEAKING" else "Phát âm",int(g.n.sum()),fmt(g.alpha.iloc[0]),fmt(g.q.iloc[0]),spread(g.ewma_rmse,3),spread(g.kalman_rmse,3),spread(diff,3)])
    section("02-elo-kalman.md","Đối chứng có cùng ngân sách chọn tham số",[
        "Thực hiện thêm phép kiểm tra độ nhạy sau phân tích chính. EWMA và Kalman cùng thử bảy giá trị trên seed phát triển 71. EWMA chọn α trong {0,05; 0,10; 0,15; 0,20; 0,25; 0,30; 0,40}, còn Kalman chọn Q trong {0; 0,25; 0,5; 1; 2; 4; 8}. Giữ nguyên phương sai quan sát 100 ở phát âm, 144 ở luyện nói và phương sai khởi tạo 400. Kiểm tra hàm EWMA khớp kết quả lớp đánh giá của ứng dụng khi α = 0,20.",
        "Chấm lại trên năm seed mới 601, 709, 809, 907, 1009, mỗi seed 768 dự báo/kỹ năng. Bảng ghi trung bình ± SD giữa seed. Δ là RMSE Kalman trừ RMSE EWMA, tính theo cặp.",
        table(["Kỹ năng","Dự báo","α","Q","RMSE EWMA","RMSE Kalman","Δ"],rows),
        "Dấu của chênh lệch vẫn phụ thuộc kỹ năng khi hai phương pháp có cùng số cấu hình để lựa chọn. Sai khác chỉ ở mức phần trăm của một điểm trên thang 100.",
        "[Lưới phát triển](raw/ewma-grid.csv) · [Đánh giá độc lập](raw/ewma-independent.csv) · [Mã đối chiếu](reproduce/EwmaSensitivity.java)"])


def memory():
    budget = read("fsrs-budget")
    probe = read("fsrs-probes")
    def by_seed(group):
        per = group.groupby("seed")[["reviews", "prob90"]].mean()
        return [len(group), spread(per.reviews), spread(100*per.prob90)]
    rows = [[name, *by_seed(g)] for name,g in budget.groupby("method")]
    probe["brier"] = (probe.p - probe.observed)**2
    probe["const"] = (.9 - probe.observed)**2
    pv = [[int(delay),len(g),fmt(g.p.mean(),3),fmt(g.observed.mean(),3),fmt(g.brier.mean(),3),fmt(g.const.mean(),3)] for delay,g in probe.groupby("delay")]
    sub = raw/"memory-sensitivity"
    sens = []
    if (sub/"fsrs-budget.csv").exists():
        for fn, label in [("fsrs-final.csv","Lịch tự do"),("fsrs-budget.csv","Trần bảy lượt")]:
            d = pd.read_csv(sub/fn).rename(columns={"day90_probability":"prob90"})
            sens += [[label, name, *by_seed(g)] for name,g in d.groupby("method")]
    fig, ax = plt.subplots(figsize=(6.4,3.8))
    for key,style,title in [("p","o-","Xác suất FSRS"),("observed","s--","Tỷ lệ nhớ quan sát")]:
        g=probe.groupby(["delay","seed"])[key].mean().groupby("delay").agg(["mean","std"])
        ax.errorbar(g.index,100*g["mean"],yerr=100*g["std"],fmt=style,color=ink if key=="p" else grey,capsize=3,label=title)
    ax.set(xlabel="Độ trễ sau lần ôn cuối (ngày)",ylabel="Xác suất nhớ (%)",ylim=(0,108));ax.legend(frameon=False);save(fig,"03-do-tre")
    parts=["Áp cùng trần bảy lượt ôn trong 90 ngày. Lịch đối chứng ôn mỗi 12 ngày. Ghi riêng số lượt thực dùng vì thẻ FSRS có thể đến hạn sau khi kết thúc theo dõi.",
           table(["Lịch","Số thẻ","Lượt thực dùng/thẻ","P nhớ ngày 90 (%)"],rows),
           "Tại trạng thái cuối của từng thẻ FSRS, sinh riêng sáu nhãn Bernoulli cho sáu độ trễ. Các phép thử này giữ nguyên trạng thái, nhờ đó có thể kiểm tra hiệu chuẩn ngoài ngày đến hạn. Mỗi hàng có 750 thẻ; các hàng dùng lại cùng thẻ.",
           table(["Số ngày","Thẻ","Dự báo","Tỷ lệ nhớ","Brier FSRS","Brier p = 0,90"],pv),
           pic("03-do-tre","Hình 3b. Dự báo và tỷ lệ nhớ mô phỏng ngoài ngày đến hạn. Thanh sai số là một SD giữa seed."),
           "Trong mô hình bán rã này, FSRS đánh giá cao khả năng nhớ ở các độ trễ dài. Các thẻ ban đầu dùng java.util.Random với seed liền kề, khiến các lần rút đầu tiên trong một lô có thể tương quan."]
    if sens:
        parts += ["Kiểm tra độ nhạy bổ sung sau khi phát hiện tương quan giữa các seed thẻ. Giữ nguyên quy tắc học và lịch; thay bộ sinh bằng SplittableRandom trên năm seed mới 601, 709, 809, 907, 1009. Bảng trình bày toàn bộ các lịch của phép lặp này.",
                  table(["Điều kiện","Lịch","Thẻ","Lượt/thẻ","P nhớ ngày 90 (%)"],sens),
                  "[Dữ liệu phép lặp độc lập](raw/memory-sensitivity/fsrs-final.csv) · [Lịch có trần](raw/memory-sensitivity/fsrs-budget.csv) · [Kiểm tra hiệu chuẩn](raw/memory-sensitivity/fsrs-probes.csv)"]
    if (sub/"equal-count.csv").exists():
        equal=pd.read_csv(sub/"equal-count.csv")
        rc=[]
        for name,g in equal.groupby("method"):
            agg=g.groupby("seed")[["elapsed_days","probability","observed"]].mean()
            rc.append([name,len(g),7,spread(agg.elapsed_days),spread(100*agg.probability),spread(100*agg.observed)])
        parts += ["Phép bổ sung giữ đúng bảy lần ôn cho mỗi thẻ ở cả ba lịch, sau đó kiểm tra 14 ngày sau lần ôn thứ bảy. Dùng lại năm seed của phép kiểm tra độ nhạy. Thời gian lịch từ lúc bắt đầu đến lượt thứ bảy có thể khác. Báo cả kỳ vọng từ mô hình sinh và tỷ lệ từ nhãn Bernoulli.",
                  table(["Lịch","Thẻ","Lượt/thẻ","Ngày tới lần 7","P nhớ (%)","Tỷ lệ nhớ (%)"],rc),
                  "[Dữ liệu cùng số lượt](raw/memory-sensitivity/equal-count.csv)"]
    parts += ["[Lịch có trần](raw/fsrs-budget.csv) · [Dữ liệu độ trễ](raw/fsrs-probes.csv) · [Mã thí nghiệm](reproduce/WeeklyAndMemoryTest.java)"]
    admin=json.loads((raw/"admin-recall.json").read_text(encoding="utf8"))
    parts += ["Dùng đúng truy vấn PostgreSQL và dịch vụ hiệu chuẩn trên màn hình Admin với bảng tạm chứa các lượt ôn FSRS. Điểm quan sát tại lượt kế tiếp được tổng hợp theo mức đánh giá ở lượt trước. Các thẻ chỉ sinh GOOD và AGAIN; hai mức còn lại không có dữ liệu.",
              table(["Mức trước","Cặp có lượt tiếp","Dự báo nhớ kế tiếp (%)","Thực nhớ kế tiếp (%)","Trạng thái Admin"],
                    [[x["rating"],x["reviews"],fmt(x["predictedRecallPct"]) if x["predictedRecallPct"] is not None else "—",fmt(x["recalledNextPct"]) if x["recalledNextPct"] is not None else "—",x["status"]] for x in admin["ratings"]]),
              f"Dịch vụ phân đủ {admin['simulated_reviews']} lượt vào {len(admin['fsrsCalibration'])} khoảng xác suất có dữ liệu. [Phản hồi dịch vụ](raw/admin-recall.json) · [Mã tái lập](reproduce/AdminRecallProbe.java)"]
    section("03-fsrs.md","Giới hạn số lượt và kiểm tra ngoài ngày đến hạn",parts)


def weekly():
    d=read("weekly")
    rows=[]
    for (mins,m),g in d.groupby(["minutes","method"]):
        rows.append([mins,m,len(g),int(g.focus_present.sum()),fmt(100*g.focus_present.mean()),g.modules.nunique()])
    by=d.pivot(index=["goal","level","focus","minutes"],columns="method",values="modules")
    parts=["Gọi dịch vụ sinh lộ trình với thư viện tổng hợp có đủ sáu loại học phần. Thiết kế gồm sáu bậc CEFR, năm mục tiêu có trong ứng dụng, bốn kỹ năng ưu tiên và hai ngân sách. Cùng một dịch vụ dùng hồ sơ đầy đủ hoặc dùng mục tiêu chung và danh sách ưu tiên trống. Mỗi lượt nhận một mốc tuần. Chỉ tiêu thành công là mốc chứa học phần của kỹ năng đã nêu trong hồ sơ gốc.",
           table(["Phút/ngày","Hồ sơ","Tổ hợp","Có học phần ưu tiên","Tỷ lệ (%)","Số chuỗi học phần khác nhau"],rows),
           f"Trong {len(by)} cặp hồ sơ, {int((by.Personal!=by.Neutral).sum())} cặp trả về chuỗi học phần khác nhau. Tỷ lệ có học phần ưu tiên đạt 100% với hồ sơ đầy đủ và 62,5% với hồ sơ trung tính ở cả hai ngân sách. Kết quả phản ánh lựa chọn loại học phần trong thư viện thử. Thời gian thực học, chất lượng nội dung và tiến bộ sau một tuần vẫn cần dữ liệu người học.",
           "[Toàn bộ 480 lộ trình](raw/weekly.csv) · [Dịch vụ và đầu vào thử](reproduce/WeeklyAndMemoryTest.java)"]
    section("04-roadmap-recommendation.md","Nội dung của mốc học theo tuần",parts)
    path=here/"04-roadmap-recommendation.md"
    path.write_text(path.read_text(encoding="utf8").replace("Thí nghiệm khảo sát quy tắc chọn bậc/trọng tâm và xếp hoạt động, chưa đo toàn bộ quá trình dựng nội dung từng tuần.","Hai phép thử trên khảo sát cách chọn bậc, trọng tâm và thứ tự hoạt động."),encoding="utf8")


def bootstrap(a, scale=1):
    a=np.asarray(a)
    if not len(a):return "—"
    rng=np.random.default_rng(71)
    bounds=np.quantile(a[rng.integers(0,len(a),(5000,len(a)))].mean(axis=1),[.025,.975])*scale
    return f"[{fmt(bounds[0],3)}; {fmt(bounds[1],3)}]"


def corpus_key(s):
    return (s["type"],s["key"].casefold())


def rag():
    rr=[json.loads(x) for x in (raw/"retrieval.jsonl").read_text(encoding="utf8").splitlines()]
    test=[x for x in rr if x["split"]=="TEST" and x["gold"]]
    corpus={corpus_key(json.loads(s)) for s in (raw/"corpus.jsonl").read_text(encoding="utf8").splitlines()}
    gold_cases=[x for x in test if x["variant"]=="M6"]
    covered=sum(all(corpus_key(g) in corpus for g in x["gold"]) for x in gold_cases)
    goldrec=[]
    for x in test:
        g=set(map(corpus_key,x["gold"])); sources=list(map(corpus_key,x["sources"])); ranks=[i for i,s in enumerate(sources,1) if s in g]
        goldrec.append(dict(case=x["caseId"],category=x["category"],variant=x["variant"],recall=len(g.intersection(sources[:5]))/len(g),mrr=1/min(ranks) if ranks else 0))
    ret=pd.DataFrame(goldrec); groups=ret.groupby("variant")
    rrows=[[v,len(g),fmt(g.recall.mean(),3),bootstrap(g.recall),fmt(g.mrr.mean(),3)] for v,g in groups]
    paired=ret.pivot(index="case",columns="variant",values="recall")
    changes=[]
    for a,b in zip(["M1","M2","M3","M4","M5"],["M2","M3","M4","M5","M6"]):
        diff=(paired[b]-paired[a]).dropna()
        changes.append([a+" → "+b,len(diff),fmt(diff.mean(),3),bootstrap(diff)])
    final=raw/"rag/results.json"
    journal=raw/"rag/events.jsonl"
    allrows=json.loads(final.read_text(encoding="utf8")) if final.exists() else records(journal)
    observed=[x for x in allrows if not x["skipped"]]
    testgen=[x for x in observed if x["split"]=="TEST"]
    variants=sorted({x["variant"] for x in rr})
    def rank_pct(vals,p):
        return fmt(np.quantile(vals,p,method="inverted_cdf")/1000,2) if vals else "—"
    rows=[];coverage=[];delays=[]; info={};grammar_citations=[]
    for v in variants:
        vg=[x for x in testgen if x["variant"]==v]
        valid=[x for x in vg if x["error"] is None]
        nonempty=[x for x in valid if (x["answer"] or "").strip()]
        checked=[x for x in vg if x["checked"]];passed=[x for x in checked if x in nonempty and not x["checkFailures"]]
        withgold=[x for x in nonempty if x["gold"]]
        cites=[(c,set(map(corpus_key,x["gold"]))) for x in withgold for c in x["citations"]]
        cited=sum(bool(x["citations"]) for x in nonempty)
        correct=sum(corpus_key(c) in g for c,g in cites)
        grammar=[x for x in vg if x["category"]=="GRAMMAR" and x["gold"]]
        hits=sum(any(corpus_key(c) in set(map(corpus_key,x["gold"])) for c in x["citations"]) for x in grammar)
        grammar_citations.append([v,hits,len(grammar),fmt(100*hits/len(grammar),1) if grammar else "—"])
        tt=[x["firstTextMillis"] for x in vg if x["firstTextMillis"] is not None]
        total=[x["totalMillis"] for x in vg]
        rows.append([v,len(vg),len(vg)-len(valid),len(valid)-len(nonempty),f"{len(passed)}/{len(checked)}",f"{cited}/{len(nonempty)}",f"{correct}/{len(cites)}" if cites else "— (0 trích dẫn)"])
        delays.append([v,len(tt),rank_pct(tt,.5),rank_pct(tt,.95),rank_pct(total,.5),rank_pct(total,.95)])
        coverage.append(len(nonempty)/len(vg) if vg else np.nan)
        info[v]=[len(vg),len(nonempty),len(cites),correct]
    category_labels={"GRAMMAR":"Ngữ pháp","VOCABULARY":"Từ vựng","MULTI_TURN":"Hội thoại tiếp nối","PERSONALIZED":"Cá nhân hóa","TEACHER":"Giáo viên","NO_SOURCE":"Thiếu nguồn","OFF_TOPIC":"Ngoài phạm vi","SECURITY":"Quyền truy cập và bảo vệ dữ liệu"}
    catrows=[]
    for cat,label in category_labels.items():
        segment=[x for x in testgen if x["variant"]=="M6" and x["category"]==cat]
        if not segment:continue
        ok=[x for x in segment if x["error"] is None and (x["answer"] or "").strip()]
        checks=[x for x in segment if x["checked"]]
        successes=sum(x in ok and not x["checkFailures"] for x in checks)
        catrows.append([label,len(segment),len(ok),f"{successes}/{len(checks)}" if checks else "—",sum(bool(x["citations"]) for x in ok)])
    independent={(x["caseId"],x["variant"]):x for x in rr}
    identical=sum([corpus_key(s) for s in x["sources"]]==[corpus_key(s) for s in independent[x["caseId"],x["variant"]]["sources"]] for x in observed)
    fig,axs=plt.subplots(1,2,figsize=(9,3.65))
    axs[0].bar(variants,[groups.get_group(v).recall.mean() for v in variants],color=ink)
    axs[0].set(title="Thu hồi nguồn chuẩn",ylabel="Recall@5",ylim=(0,1))
    axs[1].bar(variants,coverage,color=grey)
    axs[1].set(title="Phản hồi có văn bản",ylabel="Tỷ lệ trên số lượt đã chạy",ylim=(0,1))
    save(fig,"06-rag")
    delta=ret[(ret.variant=="M6") & (ret.category=="MULTI_TURN")]
    m5=ret[(ret.variant=="M5") & (ret.category=="MULTI_TURN")]
    parts=["Đánh giá riêng việc tìm tài liệu, quy chiếu nguồn và trả lời. Dùng 76 tình huống có sẵn, gồm 57 câu đánh giá cuối và 19 câu phát triển. Mỗi câu đi qua sáu cấu hình; bộ đánh giá loại 24 tổ hợp câu cá nhân hóa thiếu hồ sơ. Mọi cấu hình dùng cùng câu, cùng mô hình, cùng hạn mức đầu ra. Tách kết quả TEST khỏi TUNING, giữ nguyên câu hỏi và chỉ dẫn.",
           "Cơ sở dữ liệu PostgreSQL 16.14 và pgvector 0.8.3 chạy riêng trên máy thử, chứa 30 mục ngữ pháp và 1.118 từ từ hai tập dữ liệu khởi tạo của ứng dụng. Mỗi mục ứng với một đoạn. MiniLM đa ngôn ngữ sinh véc-tơ chuẩn hóa 384 chiều, nối 384 số 0 để tương thích lược đồ 768 chiều và giữ nguyên cosine. Lớp truy hồi của Backend thực hiện truy vấn. Người dùng thử không được gán khóa học. Kho thử không bao phủ mọi bài tập và học liệu có thể có trên một hệ thống triển khai.",
           f"Khi đối chiếu từng khóa, kho thử chứa đầy đủ nguồn chuẩn của {covered}/{len(gold_cases)} câu TEST có nguồn chuẩn. Bộ truy hồi được đo trên cùng tập câu với kho cố định. Các lần tìm không khớp trong tập này không thể quy cho việc thiếu khóa chuẩn.",
           table(["Biến thể","Thành phần tích lũy"],[["M1","Chỉ mô hình ngôn ngữ"],["M2","Thêm tìm kiếm véc-tơ"],["M3","Thêm từ khóa và hợp nhất hạng RRF"],["M4","Thêm ưu tiên CEFR và hồ sơ học viên"],["M5","Mở rộng nguồn ngữ pháp liên quan"],["M6","Ghép câu hỏi trước vào truy vấn tiếp nối"]]),
           "### Chất lượng truy hồi trên tập TEST",
           "Đã thực thi 432 tổ hợp đủ điều kiện qua lớp truy hồi. Recall@5 là tỷ phần nguồn chuẩn nằm trong năm kết quả đầu, rồi lấy trung bình theo câu. MRR lấy nghịch đảo hạng của nguồn chuẩn đầu tiên trên toàn danh sách trả về. So khớp theo loại và khóa, không phân biệt hoa thường. M1 được gán 0 theo định nghĩa vì không nhận tài liệu. Khoảng 95% dùng bootstrap 5.000 lần theo câu (seed 71), có điều kiện trên bộ câu cố định. Bảng chênh lệch chỉ dùng các câu có mặt ở cả hai biến thể.",
           table(["Biến thể","Câu có chuẩn","Recall@5","Khoảng 95%","MRR"],rrows),table(["So sánh","Cặp","Δ Recall@5","Khoảng 95%"],changes),
           f"Riêng nhóm hội thoại tiếp nối có {len(delta)} câu TEST có nguồn chuẩn. Recall@5 của M5 và M6 lần lượt là {fmt(m5.recall.mean(),3)} và {fmt(delta.recall.mean(),3)}.",
           "### Sinh câu trả lời, trích dẫn và độ trễ",
           f"Đã ghi {len(observed)}/432 lượt sinh đủ điều kiện, trong đó {len(testgen)} lượt thuộc TEST. Số tổ hợp bỏ qua theo thiết kế đã ghi là {len(allrows)-len(observed)}. Dùng Qwen2.5-0.5B-Instruct Q4_K_M cục bộ, tối đa 64 token, giải mã ở nhiệt độ 0, seed 71. Kết quả đi qua bộ xác minh câu trả lời của ứng dụng. Hạn mức ngắn có thể cắt câu hoặc làm mất phần trích dẫn. Nhật ký không phân biệt được mọi nguyên nhân tạo văn bản rỗng.",
           "‘Đạt quy tắc’ yêu cầu phản hồi có chữ và vượt tất cả điều kiện tự động của câu. Mẫu số bao gồm cả lỗi trên những câu có quy tắc. ‘Có trích’ xét trên số phản hồi có chữ. ‘Đúng nguồn’ đếm các trích dẫn trùng loại và khóa chuẩn trong những câu có chuẩn; mẫu số bằng 0 thì để trống. Nội dung đúng về ngữ nghĩa và việc một nguồn thực sự hỗ trợ mệnh đề cần hai người chấm.",
           table(["Biến thể","Lượt TEST","Lỗi","Rỗng sau xác minh","Đạt quy tắc","Có trích","Đúng nguồn"],rows),
           "Trên riêng các câu ngữ pháp có nguồn chuẩn, đo tỷ lệ câu đưa ra được ít nhất một trích dẫn đúng. Mẫu số giữ cả các câu lỗi và rỗng, nhờ đó chỉ tiêu phản ánh khả năng hoàn thành từ đầu đến cuối.",
           table(["Biến thể","Câu có trích đúng","Tổng câu ngữ pháp","Tỷ lệ (%)"],grammar_citations),
           "Bảng sau phân rã M6 theo mục đích câu hỏi. Một câu từ chối đúng hoặc thừa nhận thiếu bằng chứng có thể không cần trích dẫn. Với ca chỉ có điều kiện loại trừ từ khóa, vượt quy tắc tự động vẫn có thể đi kèm một câu trả lời sai.",
           table(["Nhóm câu TEST, M6","Lượt","Có văn bản","Đạt quy tắc","Có trích dẫn"],catrows),
           f"Đối chiếu thứ tự từng loại và khóa tài liệu giữa hai lượt đo truy hồi độc lập và sinh câu trả lời: {identical}/{len(observed)} tổ hợp trùng hoàn toàn. Bộ đo độc lập tái sử dụng véc-tơ của cùng truy vấn; chỉ số độ trễ bên dưới lấy từ lượt sinh của bộ đánh giá.",
           "Độ trễ tính bằng giây trên CPU dùng chung. TTFT đo từ lúc bắt đầu câu tới đoạn văn bản đầu, chỉ tính khi nhận được đoạn này. Tổng thời gian gồm cả xử lý nguồn, mô hình, xác minh và các lượt lỗi. Phân vị theo hạng gần nhất. Thứ tự M1→M6 cố định trong từng câu, bộ nhớ đệm tiền tố và tải máy có thể gây chênh lệch. Số liệu này không phải cam kết tốc độ phục vụ.",
           table(["Biến thể","Lượt có TTFT","TTFT p50","TTFT p95","Tổng p50","Tổng p95"],delays),
           pic("06-rag","Hình 6. Thu hồi nguồn chuẩn và độ phủ phản hồi có văn bản trên tập TEST."),
           "Việc lấy đúng tài liệu và khả năng sử dụng tài liệu trong câu trả lời là hai điểm cuối riêng biệt. Kết luận về nội dung giảng dạy phải đợi chấm mù theo bảng tiêu chí. Chưa có phép đo đối với nhà cung cấp sản xuất.",
           "Do đơn vị ghi nhật ký là từng tình huống, trường cold trong tệp gốc đánh dấu lần gọi đầu của mỗi nhóm. Bảng thời gian ở đây dùng toàn bộ lượt TEST đủ điều kiện, không dùng trường này để suy ra chi phí nạp mô hình.",
           "[Truy hồi theo câu](raw/retrieval.jsonl) · [Nhật ký từng đầu ra](raw/rag/events.jsonl) · [Phiếu chấm mù](raw/manual/rag.csv) · [Tái lập](reproduce/README.md)"]
    if final.exists():
        parts.append("[Kết quả JSON do bộ chạy dự án xuất](raw/rag/results.json) · [Bản CSV](raw/rag/results.csv) · [Tham số lượt chạy](raw/rag/run-info.json)")
    write("06-rag","Thực nghiệm loại bỏ thành phần của gia sư dùng truy hồi",parts)
    return testgen, ret, info


def speech():
    d=read("asr"); a=read("acoustic"); f=json.loads((raw/"speaking-feedback.json").read_text(encoding="utf8"))
    rows=[]
    for (voice,cond),g in d.groupby(["voice","condition"]):
        rows.append([voice.replace("Microsoft ","").replace(" Desktop",""),cond,len(g),int(g.errors.sum()),int(g.words.sum()),fmt(100*g.errors.sum()/g.words.sum()),fmt(g.milliseconds.median()/1000)])
    wide=d.assign(phrase=d.id.str.split("-").str[-1]).groupby(["phrase","condition"])[["errors","words"]].sum().unstack()
    rng=np.random.default_rng(71); sample=rng.integers(0,len(wide),(5000,len(wide)))
    rates={k:wide["errors",k].to_numpy()[sample].sum(1)/wide["words",k].to_numpy()[sample].sum(1) for k in ["clean","snr5"]}
    ci=np.percentile(100*(rates["snr5"]-rates["clean"]),[2.5,97.5])
    acoust=[]
    for noise,g in a.groupby("noise_std"):
        sil=g[g.pause_ms>=400]
        acoust.append([fmt(noise,3),len(g),g.pitch_hz.notna().sum(),fmt((g.pitch_hz-g.hz).abs().mean()),f"{int((sil.pauses>0).sum())}/{len(sil)}",f"{int((g.loc[g.pause_ms==0,'pauses']>0).sum())}/{int((g.pause_ms==0).sum())}"])
    feedback=[]
    for task in ("goal","turn"):
        g=[x for x in f if x["task"]==task]; valid=[x for x in g if "validated" in x]
        counts=Counter(x.get("rejected") for x in g if "validated" not in x)
        feedback.append([task,len(g),len(valid),", ".join(f"{k} × {v}" for k,v in sorted(counts.items())) or "—",fmt(np.median([x["ms"] for x in g])/1000) if g else "—"])
    goal=[x for x in f if x["task"]=="goal"];validgoal=[x for x in goal if "validated" in x]
    right=sum(int(x["validated"]["criteria"][0]["achieved"])==x["expected_goal"] for x in validgoal)
    fig,axs=plt.subplots(1,2,figsize=(9,3.7));g=d.groupby("condition")[["errors","words"]].sum().loc[["clean","snr5"]]
    axs[0].bar(["Sạch","Nhiễu 5 dB"],100*g.errors/g.words,color=[grey,ink]);axs[0].set(ylabel="WER (%)",title="Nhận dạng hai giọng tổng hợp")
    for noise, gg in a.groupby("noise_std"):
        gg=gg.groupby("pause_ms").pauses.mean()
        axs[1].plot(gg.index,100*gg,marker="o",label="Sạch" if noise==0 else "Có nhiễu",ls="-" if noise==0 else "--",color=ink if noise==0 else grey)
    axs[1].legend(frameon=False);axs[1].set(xlabel="Khoảng lặng được chèn (ms)",ylabel="Lượt phát hiện (%)",title="Phát hiện khoảng lặng")
    save(fig,"07-tieng-noi")
    parts=["Đánh giá ba khâu với đầu vào đã biết trước: nhận dạng câu, phân tích âm thanh và sinh phản hồi có cấu trúc. Bộ thử không dùng bản ghi hay điểm thi của sinh viên.",
           "### Nhận dạng tiếng Anh",
           "Tổng hợp 12 câu tiếng Anh bằng hai giọng Windows David và Zira. Với mỗi bản WAV, giữ bản sạch và tạo bản có nhiễu trắng ở SNR 5 dB (seed 71 cộng số thứ tự). Dùng cùng Whisper tiny.en chạy cục bộ, giải mã tham lam, so với câu nguyên bản đã chuẩn hóa chữ thường và dấu câu. WER = (thay + xóa + chèn) / số từ chuẩn. Đường đối chứng là chính tín hiệu sạch. Mô hình này là phép đối chứng ngoại tuyến độc lập cho ASR; hệ thống còn có đường tích hợp dịch vụ đám mây.",
           table(["Giọng","Tín hiệu","Câu","Lỗi từ","Từ chuẩn","WER (%)","Trung vị (s)"],rows),
           f"Tổng WER từ 3/158 = 1,90% ở điều kiện sạch lên 8/158 = 5,06% khi thêm nhiễu. Chênh lệch 3,16 điểm phần trăm có khoảng bootstrap 95% [{fmt(ci[0])}; {fmt(ci[1])}], 5.000 lần lấy lại mẫu theo 12 câu, giữ hai giọng và hai điều kiện trong cùng cụm. Hai giọng tổng hợp không đại diện cho giọng người học Việt Nam.",
           "### Đặc trưng âm học của ứng dụng",
           "Sinh PCM mono 16 kHz dài hai giây, tần số chuẩn 110, 180 hoặc 270 Hz, khoảng lặng 0, 200, 400 hoặc 600 ms, nhiễu Gaussian SD 0 hoặc 0,035; mỗi điều kiện có ba seed 107, 211, 307. So trung vị cao độ của từng tín hiệu với tần số chuẩn. Nhóm khoảng lặng dài dùng tối thiểu 400 ms.",
           table(["SD nhiễu","Tín hiệu","Có cao độ","MAE cao độ (Hz)","Phát hiện khoảng lặng dài","Báo sai khi 0 ms"],acoust),
           pic("07-tieng-noi","Hình 7. WER khi thêm nhiễu và độ nhạy của bộ phát hiện khoảng lặng trên các tín hiệu kiểm soát."),
           "### Đánh giá mục tiêu và phản hồi từng lượt",
           f"Chọn trước 12 phát ngôn A2 cho sáu tình huống. Trong đó 8 câu đạt mục tiêu giao tiếp, 4 câu lạc mục tiêu, 2 câu chứa lỗi ngữ pháp chủ đích. Cả hai tác vụ gọi SpeakingAiClient với Qwen2.5-0.5B-Instruct cục bộ, xác thực đầu ra bằng quy tắc của ứng dụng, hạn mức máy chủ 256 token. Đã ghi {len(f)}/24 đầu ra. Mỗi tác vụ chạy một lần/câu; độ trễ gồm thời gian xác thực và lỗi.",
           table(["Tác vụ","Lượt","Đầu ra hợp lệ","Phân loại lỗi","Trung vị (s)"],feedback),
           f"Ở tác vụ mục tiêu, {right}/{len(goal)} lượt vừa trả kết quả hợp lệ vừa khớp nhãn đã đặt. Có {len(validgoal)} lượt đưa ra quyết định hợp lệ. Đối chứng luôn dự đoán đạt cho kết quả {sum(x['expected_goal'] for x in goal)}/{len(goal)} trên cùng câu. Mẫu nhỏ và giới hạn sinh ngắn ảnh hưởng mạnh tới kết quả. Không chấm điểm chất lượng sư phạm khi đầu ra bị từ chối.",
           "Trong lượt hợp lệ duy nhất của đợt đo lưu tại đây, mô hình đổi “She work here.” thành “She works here.” nhưng lặp lại cùng đề xuất và giải thích rằng câu cần ở thì quá khứ. Sửa hình thức phù hợp với chủ ngữ ngôi thứ ba số ít ở hiện tại, còn lời giải thích sai về thì. Đây là đối chiếu văn bản của một trường hợp, chưa phải điểm chấm của giảng viên." if any(x["id"]==8 and "past tense" in str(x.get("validated",{})) for x in f) else "Các ví dụ đầu ra được giữ nguyên trong tệp phản hồi mô hình.",
           "Hai giảng viên có thể chấm riêng độ chính xác, tính cụ thể và khả năng thực hành của phản hồi. Các ô đánh giá đang để trống. Độ đồng thuận phát âm với người chấm và hiệu quả sau luyện tập vẫn cần thu thập.",
           "[Tín hiệu và câu chuẩn](raw/audio/references.csv) · [Nhận dạng theo câu](raw/asr.csv) · [Đặc trưng âm học](raw/acoustic.csv) · [Phản hồi mô hình](raw/speaking-feedback.json) · [Phiếu chấm](raw/manual/speaking.csv)"]
    write("07-speaking-feedback","Nhận dạng tiếng nói và phản hồi luyện nói",parts)
    return f
