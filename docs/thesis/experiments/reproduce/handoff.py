"""Render blind sheets and thesis synthesis from the measured endpoints."""
import csv
import json
import random
from collections import Counter
from pathlib import Path
import pandas as pd
from render import raw, here, write, read, table, pic, fmt
from render_extended import memory, weekly, rag, speech, corpus_key, predictive_sensitivity


def csv_file(name, fields, rows):
    path=raw/"manual"/(name+".csv")
    path.parent.mkdir(exist_ok=True)
    with path.open("w",encoding="utf-8-sig",newline="") as stream:
        writer=csv.DictWriter(stream,fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def sheets(results, responses):
    rng=random.Random(71)
    key=[];forms=[]
    cases={}
    for path in sorted((raw/"fixtures").glob("*.json")):
        data=json.loads(path.read_text(encoding="utf8"))
        for c in data["cases"]:
            cases[c["id"]]=(c,data.get("learners",{}).get(c.get("learnerRef"),{}))
    src={corpus_key(x):x["content"] for x in (json.loads(s) for s in (raw/"corpus.jsonl").read_text(encoding="utf8").splitlines())}
    rag_items=sorted((x for x in results if (x["answer"] or "").strip() and not x["error"]),key=lambda x:(x["caseId"],x["variant"]))
    rng.shuffle(rag_items)
    for i,x in enumerate(rag_items,1):
        anon=f"R{i:04d}"; key.append(dict(ma=anon,bo="RAG",ca=x["caseId"],bien_the=x["variant"]))
        passages="\n".join(f"[{z['n']}] "+src.get(corpus_key(z),z["title"] or "") for z in x["sources"])
        c,learner=cases[x["caseId"]]
        for rater in ("A","B"):
            forms.append(dict(ma=anon,nguoi_cham=rater,cau_hoi=x["question"],cefr=c.get("cefr",""),lich_su=json.dumps(c.get("history",[]),ensure_ascii=False),ho_so_gia_lap=json.dumps(learner,ensure_ascii=False),dap_an=x["answer"],tieu_chi_ca=x["rubric"],tai_lieu=passages,dung_noi_dung="",co_can_cu="",phu_hop_trinh_do="",ghi_chu=""))
    csv_file("rag",["ma","nguoi_cham","cau_hoi","cefr","lich_su","ho_so_gia_lap","dap_an","tieu_chi_ca","tai_lieu","dung_noi_dung","co_can_cu","phu_hop_trinh_do","ghi_chu"],forms)
    forms=[]
    for i,x in enumerate(sorted(responses,key=lambda x:(x["id"],x["task"])),1):
        if "validated" not in x:continue
        anon=f"S{i:03d}";key.append(dict(ma=anon,bo="Speaking",ca=x["id"],bien_the=x["task"]))
        for rater in ("A","B"):
            forms.append(dict(ma=anon,nguoi_cham=rater,cau_noi=x["text"],muc_tieu=x["goal"],phan_hoi=json.dumps(x["validated"],ensure_ascii=False),dung_loi="",cu_the="",co_the_ap_dung="",ghi_chu=""))
    csv_file("speaking",["ma","nguoi_cham","cau_noi","muc_tieu","phan_hoi","dung_loi","cu_the","co_the_ap_dung","ghi_chu"],forms)
    csv_file("mapping",["ma","bo","ca","bien_the"],key)
    csv_file("speech-fieldwork",["ma_am_thanh_an_danh","ma_nguoi_hoc_an_danh","nguoi_cham","ban_chep_doc_lap","phat_am_0_4","do_troi_chay_0_4","hoan_thanh_muc_tieu_0_4","ghi_chu"],[])
    csv_file("rater-anchors",["muc","diem","mo_ta"],[
        {"muc":"RAG: đúng nội dung","diem":"0 / 1","mo_ta":"0 nếu sai hoặc bỏ sót ý bắt buộc. 1 nếu đáp ứng tiêu chí của câu và không có lỗi làm đổi nghĩa."},
        {"muc":"RAG: có căn cứ","diem":"0 / 1 / NA","mo_ta":"Đối chiếu từng mệnh đề kiểm chứng được với nguồn được cấp. 1 nếu mọi mệnh đề cần nguồn đều được hỗ trợ, 0 nếu sai hoặc thiếu. NA nếu câu không cần nguồn."},
        {"muc":"RAG: phù hợp trình độ","diem":"0 / 1 / NA","mo_ta":"1 nếu có thể hiểu ở bậc đã cho, 0 nếu quá khó hoặc sai yêu cầu. NA khi đề không xác định bậc."},
        {"muc":"Phản hồi: đúng lỗi","diem":"0 / 1","mo_ta":"1 nếu xác định đúng vấn đề của câu và không đưa ra một sửa chữa sai. Câu không lỗi cần tránh sửa sai."},
        {"muc":"Phản hồi: cụ thể","diem":"0 / 1","mo_ta":"1 nếu chỉ rõ phần cần sửa hoặc giải thích có dẫn ví dụ tương ứng. 0 nếu nhận xét chung chung."},
        {"muc":"Phản hồi: có thể áp dụng","diem":"0 / 1","mo_ta":"1 nếu người học có thể thực hiện một bước sửa hoặc luyện phù hợp với phát ngôn."},
        {"muc":"Thu giọng thật: tiêu chí 0–4","diem":"0 / 1 / 2 / 3 / 4","mo_ta":"Theo từng tiêu chí, 0 không thể hiện, 1 đa phần chưa đạt, 2 đạt một phần, 3 đạt với ít lỗi, 4 đạt ổn định. Thiếu tín hiệu đánh dấu NA và ghi nguyên nhân."}])


def synthesis(testgen,ret,info,responses):
    eligible=len([x for x in (raw/"retrieval.jsonl").read_text(encoding="utf8").splitlines() if x])
    nvalid=sum("validated" in r for r in responses)
    counts={k:sum(x[k] for x in info.values()) for k in range(4)}
    six=info["M6"];m2=ret[ret.variant=="M2"];m6=ret[ret.variant=="M6"]
    metrics=[
        ["Bayes / Staircase","1PL, 120 người/seed × 5 seed, 5 câu","RMSE 147,38 / 204,38 điểm","Khi vừa có đoán mò vừa sai độ khó, chênh lệch giảm còn 13,94 điểm."],
        ["Elo","8.000 dự đoán cuối trên 5 quần thể mô phỏng","Log-loss 0,567; theo người 0,631; theo câu 0,632","Cùng lịch sử, dự đoán trước khi cập nhật nhãn."],
        ["Kalman / EWMA","3.840 dự đoán cuối/kỹ năng","RMSE phát âm 10,870 / 10,855; nói 12,748 / 12,779","Cả hai tốt hơn lấy điểm gần nhất trong điều kiện thử."],
        ["FSRS / lịch bảy ngày","750 cặp thẻ, 90 ngày, phép thử ban đầu","7,43 / 12,00 lượt; P nhớ ngày 90 là 73,53% / 90,82%","Có đánh đổi giữa số lượt và kỳ vọng nhớ; xem thêm trần lượt và độ nhạy."],
        ["Kế hoạch / lộ trình","576 tình huống/phương pháp; 240 cặp lộ trình tuần","Hoạt động đầu khớp kỹ năng yếu 100% / 25%; có học phần ưu tiên 100% / 62,5%","Đo khả năng đáp ứng hồ sơ. Chuỗi điểm tăng/giảm làm đổi ưu tiên ngày 2/1."],
        ["AHP","5 bộ seed, 4 mức nhiễu, đơn/gộp","Ma trận chuẩn khôi phục (0,4; 0,3; 0,2; 0,1), CR ≈ 0","Ở σ = 1,2, nhóm năm ma trận đạt ngưỡng CR ở 4/5 lần."],
        ["Gia sư RAG",f"{eligible} tổ hợp truy hồi; {len(testgen)} lượt sinh TEST",f"Recall@5 M2 {fmt(m2.recall.mean(),3)}; M6 {fmt(m6.recall.mean(),3)}",f"M6 có văn bản {six[1]}/{six[0]} lượt TEST. Chấm nội dung và dẫn chứng vẫn cần giảng viên."],
        ["Tiếng nói / phản hồi","24 WAV, hai điều kiện; 72 tín hiệu; 12 câu × 2 tác vụ",f"WER 1,90% / 5,06%; {nvalid}/{len(responses)} phản hồi qua xác thực","Giọng tổng hợp và mô hình cục bộ. Chưa đo chất lượng phát âm của người học."]]
    write("08-chapter-5-results","Kết quả thực nghiệm phục vụ Chương 5",[
        "Các thí nghiệm đánh giá sai số ước lượng, hiệu chuẩn, khả năng đáp ứng hồ sơ và chất lượng xử lý ngôn ngữ trên dữ liệu kiểm soát. Bộ câu hỏi gia sư và thuật toán lấy từ NexLingo. Nhãn năng lực, trí nhớ, tiến trình điểm và âm thanh đều có nguồn gốc tổng hợp.",
        table(["Bài toán","Mẫu đánh giá","Kết quả quan sát","Phạm vi kết luận"],metrics),
        "Trắc nghiệm Bayes giúp giảm sai số rõ nhất ở kịch bản 1PL phù hợp với mô hình. Elo cải thiện dự báo đáp án so với trung bình theo người và theo câu. Với điểm kỹ năng liên tục, khác biệt giữa Kalman và trung bình trượt mũ nhỏ và đổi chiều theo kỹ năng. Với trí nhớ, tiết kiệm lượt ôn đi kèm xác suất nhớ thấp hơn tại ngày 90 trong quá trình bán rã đã chọn.",
        "Hai phép so sánh lộ trình cho thấy hệ thống sử dụng hồ sơ và kết quả mới để đổi hoạt động. Chỉ tiêu khớp kỹ năng phản ánh hành vi của thuật toán. Để kiểm chứng tác động học tập cần một phép so sánh có bài tiền kiểm, hậu kiểm độc lập, lượng học tương đương và theo dõi bỏ học.",
        f"Gia sư trả văn bản trong {counts[1]}/{counts[0]} lượt TEST đã thực thi. Có {counts[3]}/{counts[2]} trích dẫn trùng nguồn chuẩn trên các câu có nguồn chuẩn." if counts[2] else f"Gia sư trả văn bản trong {counts[1]}/{counts[0]} lượt TEST đã thực thi. Không quan sát trích dẫn nào đủ điều kiện để ước lượng độ chính xác trích dẫn.",
        "Bộ thử tiếng nói cho thấy độ nhạy với nhiễu ở cả nhận dạng và phát hiện khoảng lặng. Tỷ lệ phản hồi qua xác thực thấp ở cấu hình mô hình nhỏ. Việc chấm tính tự nhiên, mức phù hợp sư phạm và lợi ích cho người học cần dữ liệu độc lập.",
        "[Bảng theo seed và hình từng thí nghiệm](00-summary.md) · [Việc cần đo tiếp](09-limitations-and-manual-tasks.md)"])
    links=[
        ["01","Trắc nghiệm thích ứng Bayes và Staircase","[Báo cáo](01-cat.md)"],
        ["02","Đánh giá độc lập Elo và Kalman","[Báo cáo](02-elo-kalman.md)"],
        ["03","Hiệu chuẩn và lịch ôn FSRS","[Báo cáo](03-fsrs.md)"],
        ["04","Khuyến nghị và lộ trình tuần","[Báo cáo](04-roadmap-recommendation.md)"],
        ["05","Trọng số và nhất quán AHP","[Báo cáo](05-ahp.md)"],
        ["06","Sáu cấu hình gia sư truy hồi","[Báo cáo](06-rag.md)"],
        ["07","Nhận dạng tiếng nói và phản hồi","[Báo cáo](07-speaking-feedback.md)"],
        ["08","Kết quả dùng cho luận văn","[Chương 5](08-chapter-5-results.md)"],
        ["09","Giới hạn và chấm độc lập","[Hướng dẫn](09-limitations-and-manual-tasks.md)"]]
    write("00-summary","Thực nghiệm đánh giá NexLingo",[
        "Bộ kết quả ghi nhận phép đo trên mã Backend của NexLingo trong môi trường cục bộ biệt lập. Phiên bản đối chiếu của Backend là ae35c4ce89b3d952ab7fbc22ea9caec899af30ec, Mobile là ee63a7755a04441417270a92be0cc06eaaddc1fa và Web là ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9. Đối chiếu ba kho cho thấy nơi gọi chức năng ở ứng dụng học viên và giao diện kiểm chứng Admin. Các bảng thống kê xuất từ lớp nghiệp vụ Backend và các bộ thử độc lập.",
        table(["Mục","Nội dung","Tài liệu"],links),
        pic("00-quy-trinh","Hình 0. Quy trình tạo dữ liệu, đánh giá độc lập và tổng hợp kết quả."),
        f"Đã chạy bốn kịch bản CAT, năm seed đánh giá dự báo, hai phép so sánh lịch ôn có kiểm soát và một phép lặp độ nhạy, các cấu hình hồ sơ cá nhân và bốn mức nhiễu AHP. Tầng truy hồi chạy {eligible} tổ hợp. Phần sinh câu trả lời có {len(testgen)} lượt thuộc tập TEST. Hai tác vụ phản hồi nói có {len(responses)} lượt, trong đó {nvalid} lượt được ứng dụng chấp nhận. Tất cả mô hình sinh và nhận dạng chạy trên máy cục bộ.",
        "Tám bộ kiểm thử có sẵn được chạy trên bản sao Backend, tổng cộng 56 ca đạt, gồm tính mô hình, sinh lộ trình, xếp hoạt động, phản hồi, âm học và bộ đánh giá gia sư. Đây là kiểm tra hồi quy của các thành phần được sử dụng. [Nhật ký kiểm thử](raw/logs/verification.log) · [Kiểm thử lộ trình tuần](raw/logs/weekly.log)",
        "Các kết quả định lượng mô tả điều kiện thí nghiệm. Chưa có điểm người chấm, dữ liệu học viên thật hay ước lượng tác động nhân quả đối với tiến bộ học tập. Trong từng báo cáo, đối chứng dùng cùng đầu vào và giữ đơn vị so sánh theo người, thẻ, câu hỏi hoặc cấu hình tương ứng.",
        *([f"Đã thực thi lại các phép thử số trong thư mục trống và đối chiếu {len(json.loads((raw/'numeric-repeat.json').read_text(encoding='utf8')))} bảng. Các giá trị phụ thuộc đầu vào và seed trùng khớp. Riêng CAT loại cột thời gian p95 khi đối chiếu. [Kết quả chạy lặp](raw/numeric-repeat.json)"] if (raw/"numeric-repeat.json").exists() else []),
        "[Quy trình tái lập](reproduce/README.md) · [Đối chiếu mã nguồn](reproduce/source-map.md) · [Dấu vân tay dữ liệu](raw/sha256-manifest.csv)"])


if __name__=="__main__":
    predictive_sensitivity();memory();weekly()
    testgen,ret,info=rag()
    responses=speech()
    sheets(testgen,responses)
    synthesis(testgen,ret,info,responses)
