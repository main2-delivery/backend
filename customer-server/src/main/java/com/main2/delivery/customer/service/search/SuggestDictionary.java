package com.main2.delivery.customer.service.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.customer.repository.store.MenuRepository;
import com.main2.delivery.customer.repository.store.NameCountRow;
import com.main2.delivery.customer.repository.store.StoreRepository;
import com.main2.delivery.customer.util.HangulUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 자동완성 사전 (DUDU-40)
// 가게·메뉴 이름을 자모순·초성순으로 정렬해 메모리에 두고, 앞부분이 같은 이름을 이진 탐색으로 찾음
// 서버 시작 때 한 번 만들고 10분마다 다시 만듦 → 가게·메뉴 변경은 최대 10분 뒤 자동완성에 반영
@Slf4j
@Component
@RequiredArgsConstructor
public class SuggestDictionary {

    private static final int MAX_SUGGESTIONS = 10;

    private final MenuRepository menuRepository;
    private final StoreRepository storeRepository;

    // volatile: 다시 만든 사전으로 바꿔 끼울 때 다른 요청 스레드가 바로 새 사전을 보게 함
    private volatile List<SuggestWord> byJamo = new ArrayList<>();
    private volatile List<SuggestWord> byChosung = new ArrayList<>();

    @Scheduled(fixedDelay = 600_000, initialDelay = 0)
    public void rebuild() {
        long start = System.currentTimeMillis();
        Map<String, Long> counts = new HashMap<>();
        addCounts(counts, menuRepository.findMenuNameCounts());
        addCounts(counts, storeRepository.findStoreNameCounts());

        List<SuggestWord> words = new ArrayList<>();
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            words.add(new SuggestWord(entry.getKey(), entry.getValue()));
        }
        build(words);
        log.info("자동완성 사전 {}개 생성 ({}ms)", words.size(), System.currentTimeMillis() - start);
    }

    // 정렬된 목록 두 개를 만들어 통째로 바꿔 끼움 (테스트에서도 직접 부름)
    void build(List<SuggestWord> words) {
        List<SuggestWord> jamoList = new ArrayList<>(words);
        jamoList.sort((a, b) -> a.getJamo().compareTo(b.getJamo()));
        List<SuggestWord> chosungList = new ArrayList<>(words);
        chosungList.sort((a, b) -> a.getChosung().compareTo(b.getChosung()));
        byJamo = jamoList;
        byChosung = chosungList;
    }

    // 입력한 글자로 시작하는 이름 (많이 쓰이는 순 최대 10개)
    // "칰"처럼 치다 만 글자도 자모로 풀면 "ㅊㅣㅋ" 라서 "치킨"(ㅊㅣㅋㅣㄴ)으로 이어짐
    public List<String> suggest(String query) {
        String q = HangulUtils.normalize(query);
        List<String> result = new ArrayList<>();
        if (q.isEmpty()) {
            return result;
        }
        boolean chosungOnly = HangulUtils.isChosungOnly(q);
        List<SuggestWord> list = chosungOnly ? byChosung : byJamo;
        String key = chosungOnly ? q : HangulUtils.decompose(q);

        List<SuggestWord> hits = new ArrayList<>();
        for (int i = lowerBound(list, key, chosungOnly); i < list.size(); i++) {
            if (!keyOf(list.get(i), chosungOnly).startsWith(key)) {
                break;                                   // 정렬돼 있어서 한 번 벗어나면 끝
            }
            hits.add(list.get(i));
        }
        hits.sort((a, b) -> Long.compare(b.getCount(), a.getCount()));
        for (int i = 0; i < hits.size() && result.size() < MAX_SUGGESTIONS; i++) {
            result.add(hits.get(i).getName());
        }
        return result;
    }

    // 이진 탐색: key 보다 크거나 같은 첫 위치
    private int lowerBound(List<SuggestWord> list, String key, boolean chosungOnly) {
        int low = 0;
        int high = list.size();
        while (low < high) {
            int mid = (low + high) / 2;
            if (keyOf(list.get(mid), chosungOnly).compareTo(key) < 0) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private String keyOf(SuggestWord word, boolean chosungOnly) {
        return chosungOnly ? word.getChosung() : word.getJamo();
    }

    private void addCounts(Map<String, Long> counts, List<NameCountRow> rows) {
        for (NameCountRow row : rows) {
            if (row.getName() == null || row.getName().isBlank()) {
                continue;
            }
            counts.put(row.getName(), counts.getOrDefault(row.getName(), 0L) + row.getCnt());
        }
    }
}