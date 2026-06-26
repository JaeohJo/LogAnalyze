package com.loganalyzer.analyzer;

import com.loganalyzer.model.LogEvent;
import com.loganalyzer.rule.CategoryRule;

/**
 * 로그 이벤트 내용을 바탕으로 업무 관점 대분류 카테고리를 할당하는 분석 엔진 클래스입니다.
 */
public class CategoryAnalyzer {
    private final CategoryRule categoryRule;

    /**
     * CategoryAnalyzer 생성자입니다.
     *
     * @param categoryRule 분류에 사용할 매핑 규칙
     */
    public CategoryAnalyzer(CategoryRule categoryRule) {
        this.categoryRule = categoryRule;
    }

    /**
     * 로그 이벤트의 헤더와 전체 본문을 합산하여 키워드 매칭 조회를 수행한 뒤,
     * 판별된 카테고리를 {@link LogEvent} 모델에 설정합니다.
     *
     * @param event 분류할 대상 로그 이벤트
     */
    public void analyze(LogEvent event) {
        StringBuilder textToSearch = new StringBuilder(event.getHeader());
        for (String line : event.getBodyLines()) {
            textToSearch.append(" ").append(line);
        }

        // 예외 타입 및 누적 텍스트를 규칙 사전에 넘겨 카테고리를 추정
        String category = categoryRule.classify(event.getExceptionType(), textToSearch.toString());
        event.setCategory(category);
    }
}
