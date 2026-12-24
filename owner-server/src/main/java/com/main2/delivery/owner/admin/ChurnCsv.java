package com.main2.delivery.owner.admin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 이탈 예측 CSV 만들기·읽기 (DUDU-130). ml-python app/domains/churn/csv_io.py 와 같은 모양
//   train.csv       user_id, 특징 23개, churned(0/1)
//   predict.csv     user_id, 특징 23개
//   predictions.csv user_id, probability, reasons("a|b|c")  ← ml-python 이 만듦
// 값은 전부 숫자라 따옴표·이스케이프가 필요 없음 (특징 이름도 영문 소문자·밑줄)
final class ChurnCsv {

    private ChurnCsv() {
    }

    // ordered 가 null 이면 예측용(정답 칸 없음), 있으면 학습용(여기 없으면 이탈 = 1)
    static String features(Map<Long, Map<String, Object>> features, Set<Long> ordered) {
        StringBuilder sb = new StringBuilder();
        List<String> names = null;
        for (Map.Entry<Long, Map<String, Object>> entry : features.entrySet()) {
            if (names == null) {
                names = new ArrayList<>(entry.getValue().keySet());   // SQL 칸 순서 그대로
                sb.append("user_id,").append(String.join(",", names));
                if (ordered != null) {
                    sb.append(",churned");
                }
                sb.append('\n');
            }
            sb.append(entry.getKey());
            for (String name : names) {
                sb.append(',').append(entry.getValue().get(name));
            }
            if (ordered != null) {
                sb.append(',').append(ordered.contains(entry.getKey()) ? 0 : 1);
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    static List<Prediction> predictions(String csv) {
        List<Prediction> result = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        for (int i = 1; i < lines.length; i++) {   // 0번 줄은 칸 이름
            if (lines[i].isBlank()) {
                continue;
            }
            String[] cols = lines[i].split(",", -1);
            List<String> reasons = new ArrayList<>();
            if (cols.length > 2 && !cols[2].isBlank()) {
                for (String reason : cols[2].split("\\|")) {
                    reasons.add(reason.trim());
                }
            }
            result.add(new Prediction(Long.parseLong(cols[0].trim()), Double.parseDouble(cols[1].trim()), reasons));
        }
        return result;
    }

    record Prediction(long userId, double probability, List<String> reasons) {
    }
}
