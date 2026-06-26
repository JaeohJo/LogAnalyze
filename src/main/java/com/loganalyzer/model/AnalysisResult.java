package com.loganalyzer.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 로그 파일 분석 중 발생하는 모든 지표와 수치(총 로그 건수, 에러/경고 레벨별 빈도, 
 * 예외 분류 카테고리별 빈도, 개별 예외 유형별 빈도, StackTrace 그룹화 정보)를 
 * 메모리에 누적 저장하고 관리하는 데이터 보관함 클래스입니다.
 */
public class AnalysisResult {
    /** 수집된 총 로그 건수 */
    private long totalLogCount = 0;
    /** 로그 레벨(INFO, WARN, ERROR 등)별 빈도수 맵 */
    private final Map<String, Long> levelCounts = new LinkedHashMap<>();
    /** 업무 관점 카테고리(DB, AUTH, SYSTEM 등)별 빈도수 맵 */
    private final Map<String, Long> categoryCounts = new LinkedHashMap<>();
    /** 식별된 개별 예외(NullPointerException 등)별 빈도수 맵 */
    private final Map<String, Long> exceptionCounts = new LinkedHashMap<>();
    /** 예외 타입과 발생 소스라인을 복합 키로 그룹핑한 StackTrace 통계 지도 */
    private final Map<String, StackTraceGroup> stackTraceGroups = new LinkedHashMap<>();

    public long getTotalLogCount() {
        return totalLogCount;
    }

    /**
     * 전체 읽은 로그 수 카운트를 1 증가시킵니다.
     */
    public void incrementTotalLogCount() {
        this.totalLogCount++;
    }

    public Map<String, Long> getLevelCounts() {
        return levelCounts;
    }

    /**
     * 특정 로그 레벨의 빈도를 1 증가시킵니다.
     *
     * @param level 로그 레벨 문자열
     */
    public void incrementLevel(String level) {
        Long current = levelCounts.get(level);
        levelCounts.put(level, current == null ? 1L : current + 1);
    }

    public Map<String, Long> getCategoryCounts() {
        return categoryCounts;
    }

    /**
     * 특정 카테고리(업무 분류)의 빈도를 1 증가시킵니다.
     *
     * @param category 카테고리 문자열
     */
    public void incrementCategory(String category) {
        Long current = categoryCounts.get(category);
        categoryCounts.put(category, current == null ? 1L : current + 1);
    }

    public Map<String, Long> getExceptionCounts() {
        return exceptionCounts;
    }

    /**
     * 특정 예외 유형(클래스명)의 누적 빈도를 1 증가시킵니다.
     *
     * @param exceptionName 예외 클래스 심플 네임
     */
    public void incrementException(String exceptionName) {
        Long current = exceptionCounts.get(exceptionName);
        exceptionCounts.put(exceptionName, current == null ? 1L : current + 1);
    }

    public Map<String, StackTraceGroup> getStackTraceGroups() {
        return stackTraceGroups;
    }

    /**
     * 동일 예외 및 소스코드 발생지점(Location)별 StackTrace 그룹에 새로운 집계건을 누적시킵니다.
     * 첫 발생 시 그룹 객체를 생성하고, 이후 발생 시에는 빈도 증분 및 유니크 원인(reason), 실행 맥락(context) 정보, 원본 로그 예시(rawLog)를 추가합니다.
     *
     * @param exceptionType 예외 클래스 심플 네임
     * @param location      에러 발생 파일 및 라인 위치
     * @param reason        예외가 품고 있는 상세 에러 설명
     * @param context       실행 상황의 로깅 메시지 (전달인자 포함)
     * @param rawLog        날것의 실제 원본 StackTrace 로그
     */
    public void addStackTraceOccurrence(String exceptionType, String location, String reason, String context, String rawLog) {
        String key = exceptionType + "@" + location;
        StackTraceGroup group = stackTraceGroups.get(key);
        if (group == null) {
            group = new StackTraceGroup(exceptionType, location);
            stackTraceGroups.put(key, group);
        }
        group.increment();
        group.addReason(reason);
        group.addContext(context);
        group.addRawLogExample(rawLog, reason);
    }
}
