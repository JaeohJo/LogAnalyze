package com.loganalyzer.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 예외 타입과 발생 위치(소스코드 라인 번호)를 기준으로 StackTrace 장애 현황을 그룹화하여 누적 통계를 쌓는 모델 클래스입니다.
 * 동일 소스라인에서 발생한 다양한 세부 예외 사유(Reasons) 및 실행 전달인자(Contexts) 목록을 중복 없이 수집합니다.
 */
public class StackTraceGroup {
    /** 예외 타입 */
    private final String exceptionType;
    /** 에러 발생 코드 위치 (예: UserService.java:120) */
    private final String location;
    /** 이 위치에서 예외가 발생한 총 빈도 횟수 */
    private int count;
    /** 상세 에러 예외 원인 메시지들의 중복 없는 목록 */
    private final Set<String> reasons = new LinkedHashSet<>();
    /** 에러 발생 당시의 비즈니스 실행 로그 메시지(인자 정보 포함)들의 중복 없는 목록 */
    private final Set<String> contexts = new LinkedHashSet<>();
    /** 실제 발생 상황을 재현/확인할 수 있는 원본 로그 덤프 텍스트 예시 (최대 2개 적재) */
    private final List<String> rawLogExamples = new ArrayList<>();
    /** rawLogExamples의 예외 발생 상세 사유 저장 리스트 */
    private final List<String> rawLogReasons = new ArrayList<>();
    /** rawLogExamples의 SQL ID 저장 리스트 */
    private final List<String> rawLogSqlIds = new ArrayList<>();

    /**
     * StackTraceGroup 생성자입니다.
     *
     * @param exceptionType 예외 타입 이름
     * @param location      발생 파일 및 라인 위치 정보
     */
    public StackTraceGroup(String exceptionType, String location) {
        this.exceptionType = exceptionType;
        this.location = location;
        this.count = 0;
    }

    public String getExceptionType() {
        return exceptionType;
    }

    public String getLocation() {
        return location;
    }

    public int getCount() {
        return count;
    }

    /**
     * 발생 빈도를 1만큼 증가시킵니다.
     */
    public void increment() {
        this.count++;
    }

    public Set<String> getReasons() {
        return reasons;
    }

    /**
     * 에러 원인 사유를 수집 세트에 추가합니다. 공백이 아닌 유효값일 경우에만 수집하며, 중복은 Set 구조에 의해 자동 방지됩니다.
     *
     * @param reason 추가할 원인 상세 메시지
     */
    public void addReason(String reason) {
        if (reason != null && !reason.trim().isEmpty()) {
            reasons.add(reason.trim());
        }
    }

    public Set<String> getContexts() {
        return contexts;
    }

    /**
     * 에러 당시 실행 맥락(인자) 메시지를 수집 세트에 추가합니다. 공백이 아닌 유효값일 경우에만 수집하며, 중복은 자동 방지됩니다.
     *
     * @param context 추가할 정제 로그 메시지
     */
    public void addContext(String context) {
        if (context != null && !context.trim().isEmpty()) {
            String normalized = context.trim();
            // 숫자 및 특수문자로 시작하는 일련번호/트랜잭션 ID 패턴 정규식 제거
            normalized = normalized.replaceAll("^\\d+\\.\\s*", "");
            normalized = normalized.replaceAll("^#\\d+\\s*", "");
            normalized = normalized.replaceAll("^\\[\\d+\\]\\s*", "");
            contexts.add(normalized.trim());
        }
    }

    public List<String> getRawLogExamples() {
        return rawLogExamples;
    }

    /**
     * 분석 재현을 위한 원본 로그 덤프 텍스트를 최대 2개까지 수집 리스트에 추가합니다.
     * 동일한 SQL ID를 가진 쿼리에 대해서는 실패 사유(Exception 이유)가 동일할 경우 중복으로 판단하여 하나만 유지합니다.
     *
     * @param rawLog 가공 전 전체 원본 스택트레이스 로그
     * @param reason 예외 발생 상세 이유
     */
    public void addRawLogExample(String rawLog, String reason) {
        if (rawLog == null || rawLog.trim().isEmpty()) {
            return;
        }

        String sqlId = extractSqlId(rawLog);
        String normReason = reason != null ? reason.trim() : "";

        // 1. 동일한 텍스트 로그가 이미 있는 경우 스킵
        if (rawLogExamples.contains(rawLog)) {
            return;
        }

        // 2. SQL ID가 동일하고 Exception 발생 원인(reason)도 동일하다면 스킵
        if (sqlId != null) {
            for (int i = 0; i < rawLogExamples.size(); i++) {
                String existingSqlId = rawLogSqlIds.get(i);
                String existingReason = rawLogReasons.get(i);
                if (sqlId.equals(existingSqlId) && normReason.equals(existingReason)) {
                    return;
                }
            }
        }

        // 최대 2개 수집
        if (rawLogExamples.size() < 2) {
            rawLogExamples.add(rawLog);
            rawLogReasons.add(normReason);
            rawLogSqlIds.add(sqlId != null ? sqlId : "");
        }
    }

    /**
     * 로그 텍스트 내에서 주석 처리된 SQL ID를 추출합니다.
     *
     * @param rawLog 대상 로그 텍스트
     * @return 추출된 SQL ID 문자열 (없으면 null)
     */
    private String extractSqlId(String rawLog) {
        if (rawLog == null) {
            return null;
        }
        int start = rawLog.indexOf("/*");
        if (start != -1) {
            int end = rawLog.indexOf("*/", start);
            if (end != -1) {
                return rawLog.substring(start + 2, end).trim();
            }
        }
        return null;
    }
}
