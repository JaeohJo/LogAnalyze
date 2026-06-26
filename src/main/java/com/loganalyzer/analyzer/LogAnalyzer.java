package com.loganalyzer.analyzer;

import com.loganalyzer.model.AnalysisResult;
import com.loganalyzer.model.LogEvent;
import com.loganalyzer.rule.CategoryRule;
import java.io.File;
import java.io.IOException;

/**
 * 로그 분석 전체 과정을 오케스트레이션(조율)하는 핵심 분석 통제 클래스입니다.
 * {@link LogReader}로부터 생성된 이벤트를 넘겨받아 예외 추출, 분류기 등을 태운 뒤 최종 집계 결과에 반영합니다.
 */
public class LogAnalyzer {
    private final LogReader logReader;
    private final ExceptionAnalyzer exceptionAnalyzer;
    private final CategoryAnalyzer categoryAnalyzer;
    private final AnalysisResult result;

    /**
     * LogAnalyzer 생성자입니다. 내부 각 처리기들과 통계 결과 모델을 초기화합니다.
     *
     * @param categoryRule 분류에 활용될 동적 규칙 인스턴스
     */
    public LogAnalyzer(CategoryRule categoryRule) {
        this.logReader = new LogReader();
        this.exceptionAnalyzer = new ExceptionAnalyzer();
        this.categoryAnalyzer = new CategoryAnalyzer(categoryRule);
        this.result = new AnalysisResult();
    }

    /**
     * 단일 파일을 읽어 스트리밍 형태로 로그 이벤트를 파싱 및 수집합니다.
     *
     * @param file 분석할 로그 파일 객체
     * @throws IOException 파일 입력 오류 시
     */
    public void analyzeFile(File file) throws IOException {
        logReader.read(file, new LogReader.LogEventCallback() {
            @Override
            public void onLogEvent(LogEvent event) {
                processEvent(event);
            }
        });
    }

    /**
     * 콜백에 의해 수집된 개별 {@link LogEvent}의 속성을 정밀 검사하여 누적 합산 통계를 채웁니다.
     * ERROR 로그에 대해서는 추가 예외 분석, 분류 매핑, StackTrace 소스라인 그룹화를 실행합니다.
     *
     * @param event 가공 조립된 로그 이벤트 정보
     */
    private void processEvent(LogEvent event) {
        // 1. 전체 유효 로그 수 카운팅 및 레벨별 집계 수행
        result.incrementTotalLogCount();
        String level = event.getLevel();
        if (level != null && !level.equals("UNKNOWN")) {
            result.incrementLevel(level);
        }

        // 2. ERROR 로그를 대상으로 상세 입체 집계 수행
        if ("ERROR".equals(level)) {
            // 예외명, 예외 메시지, 발생 파일/라인 추적 실행
            exceptionAnalyzer.analyze(event);
            // 비즈니스 성격별 카테고리 정의 매핑
            categoryAnalyzer.analyze(event);

            // 최종 카테고리 통계 증분
            result.incrementCategory(event.getCategory());

            // 유효 예외가 검출된 경우 통계 및 StackTrace 병합 그룹화 처리
            if (event.getExceptionType() != null) {
                result.incrementException(event.getExceptionType());

                if (event.getStackTraceLocation() != null) {
                    result.addStackTraceOccurrence(
                        event.getExceptionType(),
                        event.getStackTraceLocation(),
                        event.getExceptionMessage(),
                        event.getCleanMessage(),
                        event.getRawLogText()
                    );
                }
            }
        }
    }

    /**
     * 수집된 누적 집계 결과 전체를 반환합니다.
     *
     * @return 누적 결과 객체
     */
    public AnalysisResult getResult() {
        return result;
    }
}
