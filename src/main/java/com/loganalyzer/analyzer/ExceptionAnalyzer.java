package com.loganalyzer.analyzer;

import com.loganalyzer.model.LogEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 로그 이벤트로부터 구체적인 예외 유형(Exception/Error 클래스명), 
 * 예외가 유발된 발생 상세 원인 메시지, 실행 당시 전달인자가 들어간 순수 로그 맥락, 
 * 그리고 StackTrace 내 최적의 애플리케이션 발생 소스 위치를 추출하는 분석 파서 클래스입니다.
 */
public class ExceptionAnalyzer {
    /** 자바 예외/에러 명명 패턴 정규식 */
    private static final Pattern EXCEPTION_PATTERN = Pattern.compile("\\b([a-zA-Z_][a-zA-Z0-9_]*\\.)*([a-zA-Z_][a-zA-Z0-9_]*(?:Exception|Error))\\b");
    /** 자바 StackTrace 단일 프레임 파싱용 정규식 (클래스, 메소드, 파일명, 라인 수 추출) */
    private static final Pattern STACK_TRACE_LINE_PATTERN = Pattern.compile("^\\s*at\\s+([a-zA-Z0-9_$./]+)\\.([a-zA-Z0-9_$<>]+)\\(([^:)]+):(\\d+)\\)");

    /**
     * 로그 이벤트의 정보를 분석하여 예외 타입, 상세 원인 사유, 실행 맥락 메시지, StackTrace 최초 소스 파일 라인 정보를 바인딩합니다.
     *
     * @param event 분석 결과를 설정할 대상 로그 이벤트 객체
     */
    public void analyze(LogEvent event) {
        String foundFullException = null;
        String foundSimpleException = null;

        // 1. 로그 시작 줄(Header)에서 예외 형태 검색
        Matcher headerMatcher = EXCEPTION_PATTERN.matcher(event.getHeader());
        if (headerMatcher.find()) {
            foundFullException = headerMatcher.group(0);
            foundSimpleException = headerMatcher.group(2);
        }

        // 2. 로그 본문 내용(Body)에서 예외 형태 검색
        for (String line : event.getBodyLines()) {
            Matcher bodyMatcher = EXCEPTION_PATTERN.matcher(line);
            if (bodyMatcher.find()) {
                foundFullException = bodyMatcher.group(0);
                foundSimpleException = bodyMatcher.group(2);
                break;
            }
        }

        // 3. 예외 형태 검출 시 상세 예외 메시지(발생 원인) 추출
        if (foundSimpleException != null) {
            event.setExceptionType(foundSimpleException);
            event.setExceptionFullName(foundFullException);

            String exceptionMessage = null;
            String exceptionLine = null;
            if (event.getHeader().contains(foundSimpleException)) {
                exceptionLine = event.getHeader();
            } else {
                for (String line : event.getBodyLines()) {
                    if (line.contains(foundSimpleException)) {
                        exceptionLine = line;
                        break;
                    }
                }
            }

            if (exceptionLine != null) {
                String targetSearch = (foundFullException != null) ? foundFullException : foundSimpleException;
                int idx = exceptionLine.indexOf(targetSearch);
                if (idx != -1) {
                    int colonIndex = exceptionLine.indexOf(":", idx + targetSearch.length());
                    if (colonIndex != -1) {
                        exceptionMessage = exceptionLine.substring(colonIndex + 1).trim();
                    }
                }
            }
            
            StringBuilder fullMessage = new StringBuilder(exceptionMessage != null ? exceptionMessage : "");
            for (String line : event.getBodyLines()) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.startsWith("at ") || STACK_TRACE_LINE_PATTERN.matcher(trimmed).find()) {
                    break;
                }
                if (trimmed.startsWith("Caused by:")) {
                    break;
                }
                if (exceptionLine != null && exceptionLine.contains(trimmed)) {
                    continue;
                }

                // SQL 쿼리 로깅 본문은 Exception Message 수집 대상에서 제외
                String upper = trimmed.toUpperCase();
                boolean isSqlQuery = upper.startsWith("SELECT") || 
                                     upper.startsWith("INSERT") || 
                                     upper.startsWith("UPDATE") || 
                                     upper.startsWith("DELETE") ||
                                     upper.startsWith("VALUES");
                
                // BindException 관련 유효성 검증 에러 내용이나 명시적인 rejected value 포함 줄만 추가 수집
                if (!isSqlQuery && (event.getExceptionType().equals("BindException") || 
                                    trimmed.contains("rejected value") || 
                                    trimmed.startsWith("Field error"))) {
                    if (fullMessage.length() > 0) {
                        fullMessage.append(" | ");
                    }
                    fullMessage.append(trimmed);
                }
            }
            exceptionMessage = fullMessage.toString().trim();
            if (exceptionMessage.isEmpty()) {
                exceptionMessage = "No message detail";
            }
            event.setExceptionMessage(exceptionMessage);
        }

        // 4. 로그 헤더에서 날짜, 스레드, 로거명, 레벨을 제거하여 순수한 로그 메시지(인자/맥락 정보)를 정제
        String cleanMsg = cleanLogMessage(event.getHeader(), foundSimpleException);
        event.setCleanMessage(cleanMsg);

        // 5. StackTrace 분석을 통해 소스코드 최초 에러 유발 위치 추적
        String firstFrameLoc = null;
        String appFrameLoc = null;

        for (String line : event.getBodyLines()) {
            Matcher matcher = STACK_TRACE_LINE_PATTERN.matcher(line);
            if (matcher.find()) {
                String className = matcher.group(1);
                String methodName = matcher.group(2);
                String fileName = matcher.group(3);
                String lineNumber = matcher.group(4);
                String loc = className + "." + methodName + " (" + fileName + ":" + lineNumber + ")";

                if (firstFrameLoc == null) {
                    firstFrameLoc = loc;
                }

                // JDK 및 프레임워크 프레임을 배제한 최초의 비즈니스 소스 파일 프레임을 특정
                if (!isSystemPackage(className)) {
                    appFrameLoc = loc;
                    break;
                }
            }
        }

        // 비즈니스 프레임이 검출되면 해당 라인을 기준으로 병합 그룹화하고, 없으면 예외 최상위 프레임 사용
        if (appFrameLoc != null) {
            event.setStackTraceLocation(appFrameLoc);
        } else if (firstFrameLoc != null) {
            event.setStackTraceLocation(firstFrameLoc);
        }
    }

    /**
     * 날짜, 시간, 로거명, 스레드명, 로그레벨, 그리고 후위에 붙는 예외명을 제거하여 순수 에러 메시지(실행 인자 및 내용)를 깔끔하게 다듬어 줍니다.
     *
     * @param header        로그 이벤트의 첫 라인 텍스트
     * @param exceptionName 발견된 예외 이름
     * @return 정제된 로그 내용
     */
    private String cleanLogMessage(String header, String exceptionName) {
        String message = header;
        // 보통의 로깅 형식이 ' - ' 또는 ' : ' 구분 기호를 사용해 본문을 나누므로 분할 추출
        int dashIndex = header.indexOf(" - ");
        if (dashIndex != -1) {
            message = header.substring(dashIndex + 3);
        } else {
            int colonIndex = header.indexOf(" : ");
            if (colonIndex != -1) {
                message = header.substring(colonIndex + 3);
            }
        }

        if (exceptionName != null) {
            if (message.endsWith(exceptionName)) {
                message = message.substring(0, message.length() - exceptionName.length()).trim();
                if (message.endsWith(":") || message.endsWith("-")) {
                    message = message.substring(0, message.length() - 1).trim();
                }
            } else if (message.contains(exceptionName)) {
                int idx = message.indexOf(exceptionName);
                if (idx > 0) {
                    String sub = message.substring(0, idx).trim();
                    if (sub.endsWith(":") || sub.endsWith("-")) {
                        sub = sub.substring(0, sub.length() - 1).trim();
                    }
                    if (!sub.isEmpty()) {
                        message = sub;
                    }
                }
            }
        }
        return message.trim();
    }

    /**
     * 주어진 클래스 패키지 경로를 확인하여 JDK 표준 내장 라이브러리 또는 주요 서드파티 프레임워크인지 여부를 판별합니다.
     *
     * @param className 검사할 전체 패키지 경로를 포함한 클래스 이름
     * @return 표준/시스템 라이브러리인 경우 true, 사용자 정의 애플리케이션 영역인 경우 false
     */
    private boolean isSystemPackage(String className) {
        return className.startsWith("java.") ||
               className.startsWith("javax.") ||
               className.startsWith("sun.") ||
               className.startsWith("com.sun.") ||
               className.startsWith("org.apache.") ||
               className.startsWith("org.springframework.") ||
               className.startsWith("org.hibernate.") ||
               className.startsWith("org.eclipse.") ||
               className.startsWith("tomcat.") ||
               className.startsWith("org.tomcat.") ||
               className.startsWith("jdk.internal.");
    }
}
