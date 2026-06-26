package com.loganalyzer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 단일 로그 이벤트를 추상화한 데이터 모델 클래스입니다.
 * 로그의 시작 라인(Header) 및 예외 스택 트레이스(Body) 내용을 보관하며, 
 * 예외 타입, 에러 상세 원인 사유, 실행 컨텍스트(인자) 등의 가공 데이터를 보관합니다.
 */
public class LogEvent {
    /** 로그 파일 내 첫 번째 매칭 시작 라인 (예: 날짜 및 공통 정보 포함) */
    private final String header;
    /** 식별된 로그 레벨 (ERROR, WARN, INFO, DEBUG 등) */
    private final String level;
    /** 에러 상세 추적 내용(StackTrace) 등 두 번째 줄부터의 본문 리스트 */
    private final List<String> bodyLines = new ArrayList<>();
    /** 심플 예외 유형 이름 (예: NullPointerException) */
    private String exceptionType;
    /** 정밀 패키지명 포함 예외 전체 유형 이름 (예: java.lang.NullPointerException) */
    private String exceptionFullName;
    /** StackTrace 내에서 특정된 최종 분석 소스 라인 (예: UserService.java:120) */
    private String stackTraceLocation;
    /** 동적 규칙에 의해 맵핑 결정된 카테고리 (기본값: UNKNOWN) */
    private String category = "UNKNOWN";
    /** 예외 세부 오류 설명 내용 (발생 원인 메시지) */
    private String exceptionMessage;
    /** 날짜와 로거, 예외명 등을 제외한 순수한 본문 로그 텍스트 (실행 맥락 / 파라미터 정보) */
    private String cleanMessage;
    /** 에러가 로깅되었던 파일 상의 실제 원본 라인 전체 (JBoss prefix 및 StackTrace 포함) */
    private final List<String> originalLines = new ArrayList<>();

    public void addOriginalLine(String line) {
        originalLines.add(line);
    }

    public List<String> getOriginalLines() {
        return originalLines;
    }

    private static final java.util.regex.Pattern JBOSS_STDOUT_PREFIX = java.util.regex.Pattern.compile("^(\\d{4}[-/.]\\d{2}[-/.]\\d{2}\\s+)?\\d{2}:\\d{2}:\\d{2}[,\\.]\\d{3}\\s+[A-Z]+\\s+\\[stdout\\]\\s+\\([^)]+\\)\\s*");
    private static final java.util.regex.Pattern STACK_TRACE_PATTERN = java.util.regex.Pattern.compile("^\\s*at\\s+[a-zA-Z0-9_$./]+\\.[a-zA-Z0-9_$<>]+\\([^:)]+:\\d+\\)");
    private static final java.util.regex.Pattern STACK_TRACE_UNKNOWN_SOURCE = java.util.regex.Pattern.compile("^\\s*at\\s+[a-zA-Z0-9_$./]+\\.[a-zA-Z0-9_$<>]+\\((Unknown Source|Native Method)?\\)");

    private boolean isStackTraceLine(String line) {
        if (line == null) {
            return false;
        }
        String cleaned = line;
        java.util.regex.Matcher matcher = JBOSS_STDOUT_PREFIX.matcher(line);
        if (matcher.find()) {
            cleaned = line.substring(matcher.end());
        }
        String trimmed = cleaned.trim();
        if (trimmed.startsWith("at ") || trimmed.startsWith("Caused by:")) {
            return true;
        }
        if (STACK_TRACE_PATTERN.matcher(trimmed).find() || STACK_TRACE_UNKNOWN_SOURCE.matcher(trimmed).find()) {
            return true;
        }
        return false;
    }

    /**
     * 수집된 모든 원본 라인을 하나의 통합 멀티라인 문자열로 재결합하여 반환합니다.
     * (단, StackTrace에 해당하는 라인은 제외합니다.)
     *
     * @return 개행 문자로 조인된 날것의 전체 로그 텍스트 (StackTrace 제외)
     */
    public String getRawLogText() {
        StringBuilder sb = new StringBuilder();
        for (String line : originalLines) {
            if (isStackTraceLine(line)) {
                continue;
            }
            sb.append(line).append("\n");
        }
        return sb.toString();
    }

    /**
     * LogEvent 생성자입니다.
     *
     * @param header 로그 시작 라인 텍스트
     * @param level  판별된 로그 레벨
     */
    public LogEvent(String header, String level) {
        this.header = header;
        this.level = level;
    }

    public String getExceptionMessage() {
        return exceptionMessage;
    }

    public void setExceptionMessage(String exceptionMessage) {
        this.exceptionMessage = exceptionMessage;
    }

    public String getCleanMessage() {
        return cleanMessage;
    }

    public void setCleanMessage(String cleanMessage) {
        this.cleanMessage = cleanMessage;
    }

    public String getHeader() {
        return header;
    }

    public String getLevel() {
        return level;
    }

    public List<String> getBodyLines() {
        return bodyLines;
    }

    /**
     * 두 번째 줄 이하의 로그 본문을 한 줄씩 추가합니다.
     *
     * @param line 본문 줄 텍스트
     */
    public void addBodyLine(String line) {
        bodyLines.add(line);
    }

    public String getExceptionType() {
        return exceptionType;
    }

    public void setExceptionType(String exceptionType) {
        this.exceptionType = exceptionType;
    }

    public String getExceptionFullName() {
        return exceptionFullName;
    }

    public void setExceptionFullName(String exceptionFullName) {
        this.exceptionFullName = exceptionFullName;
    }

    public String getStackTraceLocation() {
        return stackTraceLocation;
    }

    public void setStackTraceLocation(String stackTraceLocation) {
        this.stackTraceLocation = stackTraceLocation;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }
}
