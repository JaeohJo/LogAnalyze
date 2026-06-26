package com.loganalyzer.analyzer;

import com.loganalyzer.model.LogEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 대용량 로그 파일을 전체 로드하지 않고 줄 단위로 스트리밍하며 분석 대상 객체인 {@link LogEvent}를 조립하는 클래스입니다.
 */
public class LogReader {
    /** 로그 헤더 줄의 첫 부분에 오는 일반 날짜/시간 포맷 정규식 (예: 2026-06-25 또는 [2026-06-25) */
    private static final Pattern DATE_PATTERN = Pattern.compile("^(\\[?\\d{4}[-/.]\\d{2}[-/.]\\d{2})|^(\\[?\\d{2}:\\d{2}:\\d{2})");

    /** JBoss/WildFly 등 WAS가 표준 출력(stdout)을 재채집해 로깅할 때 붙이는 접두사 래핑 정규식 */
    private static final Pattern JBOSS_STDOUT_PREFIX = Pattern.compile("^(\\d{4}[-/.]\\d{2}[-/.]\\d{2}\\s+)?\\d{2}:\\d{2}:\\d{2}[,\\.]\\d{3}\\s+[A-Z]+\\s+\\[stdout\\]\\s+\\([^)]+\\)\\s*");

    /**
     * 조립 완료된 개별 로그 이벤트를 수신하기 위한 콜백 인터페이스입니다.
     */
    public interface LogEventCallback {
        /**
         * 단일 로그 이벤트(한 개의 에러 로그와 여러 줄의 StackTrace 본문 포함)의 파싱이 끝났을 때 호출됩니다.
         *
         * @param event 가공 완료된 로그 이벤트 객체
         */
        void onLogEvent(LogEvent event);
    }

    /**
     * 지정된 파일을 UTF-8 형식의 {@link BufferedReader}를 통해 줄 단위로 스트리밍 분석합니다.
     * 새로운 로그 시작 부분(날짜 또는 로그 레벨 포함)을 만나면 이전 이벤트를 콜백으로 넘기고 다음 이벤트를 시작합니다.
     *
     * @param file     읽을 로그 파일 객체
     * @param callback 조립 완료된 이벤트를 전달받을 콜백 객체
     * @throws IOException 파일 스트림 오류 발생 시
     */
    public void read(File file, LogEventCallback callback) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            String line;
            LogEvent currentEvent = null;

            while ((line = reader.readLine()) != null) {
                // WAS 래핑 프레임을 벗겨내어 알맹이 줄 획득
                String cleanedLine = cleanJBossWrapper(line);

                // 1. 해당 줄이 새로운 로그의 헤더(첫 시작선)인 경우
                if (isLogHeader(cleanedLine)) {
                    if (currentEvent != null) {
                        callback.onLogEvent(currentEvent);
                    }
                    String level = detectLevel(cleanedLine);
                    currentEvent = new LogEvent(cleanedLine, level != null ? level : "UNKNOWN");
                    currentEvent.addOriginalLine(line);
                } else {
                    // 2. 헤더가 아니라면 기존 에러의 스택 트레이스나 래핑된 연속 메시지로 판단하여 추가
                    if (currentEvent != null) {
                        currentEvent.addBodyLine(cleanedLine);
                        currentEvent.addOriginalLine(line);
                    } else {
                        // 로그 파일 첫 줄부터 헤더 없이 텍스트가 시작될 경우 더미 로그 이벤트를 임시 생성
                        String level = detectLevel(cleanedLine);
                        currentEvent = new LogEvent(cleanedLine, level != null ? level : "UNKNOWN");
                        currentEvent.addOriginalLine(line);
                    }
                }
            }

            // 마지막 파일 끝 도달 시 남아있는 이벤트 최종 콜백
            if (currentEvent != null) {
                callback.onLogEvent(currentEvent);
            }
        }
    }

    /**
     * JBoss/WildFly WAS 로거가 표준출력(System.out)에 강제로 씌운 로거 헤더 접두사(예: 00:00:45,377 INFO [stdout] (thread))를 제거하여
     * 실질적인 원래 에러 메시지와 StackTrace 알맹이만 남기도록 정제합니다.
     *
     * @param line 원본 파일 줄
     * @return 래핑 헤더가 제거된 본래의 로그 줄
     */
    private String cleanJBossWrapper(String line) {
        if (line == null) {
            return null;
        }
        Matcher matcher = JBOSS_STDOUT_PREFIX.matcher(line);
        if (matcher.find()) {
            return line.substring(matcher.end());
        }
        return line;
    }

    /**
     * 특정 라인이 새로운 로그 이벤트의 시작인지 판별합니다.
     * 첫 글자가 숫자, 대괄호('['), 혹은 표준 로그 레벨(ERROR, INFO 등)로 시작하는지 판단합니다.
     *
     * @param line 읽어온 한 줄의 로그 텍스트
     * @return 로그 헤더 매칭 여부
     */
    private boolean isLogHeader(String line) {
        if (line == null || line.isEmpty()) {
            return false;
        }
        char first = line.charAt(0);
        if (Character.isDigit(first) || first == '[') {
            return DATE_PATTERN.matcher(line).find();
        }
        if (line.startsWith("ERROR ") || line.startsWith("WARN ") || line.startsWith("INFO ") || line.startsWith("DEBUG ")) {
            return true;
        }
        return false;
    }

    /**
     * 로그 라인 앞쪽 영역(약 120자 내외)에서 로그 레벨(ERROR, WARN, INFO, DEBUG)을 신속하게 식별합니다.
     * 정규식 엔진의 부하를 피하고 속도 최적화를 위해 문자열 포함 연산(`contains`)을 사용합니다.
     *
     * @param line 읽어온 한 줄의 로그 텍스트
     * @return 감지된 로그 레벨 문자열 (없으면 null)
     */
    private String detectLevel(String line) {
        String prefix = line.length() > 120 ? line.substring(0, 120) : line;
        if (prefix.contains(" ERROR ") || prefix.contains("[ERROR]") || prefix.contains("ERROR:") || prefix.startsWith("ERROR ")) {
            return "ERROR";
        }
        if (prefix.contains(" WARN ") || prefix.contains("[WARN]") || prefix.contains("WARN:") || prefix.startsWith("WARN ") || prefix.contains(" WARNING ") || prefix.contains("[WARNING]")) {
            return "WARN";
        }
        if (prefix.contains(" INFO ") || prefix.contains("[INFO]") || prefix.contains("INFO:") || prefix.startsWith("INFO ")) {
            return "INFO";
        }
        if (prefix.contains(" DEBUG ") || prefix.contains("[DEBUG]") || prefix.contains("DEBUG:") || prefix.startsWith("DEBUG ")) {
            return "DEBUG";
        }
        return null;
    }
}
