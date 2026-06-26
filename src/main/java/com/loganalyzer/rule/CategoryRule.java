package com.loganalyzer.rule;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * 로그 이벤트의 카테고리 매핑 규칙을 로드하고 관리하는 클래스입니다.
 * 내장된 기본 설정 사전(rules.properties)을 기반으로 하며, 작업 디렉토리에 외부 rules.properties가 존재하면 동적으로 오버라이드합니다.
 */
public class CategoryRule {
    /** 키워드/예외클래스명과 카테고리 간의 매핑 규칙 맵 */
    private final Map<String, String> rules = new LinkedHashMap<>();

    /**
     * CategoryRule 생성자입니다.
     * 기본 규칙을 메모리에 탑재한 뒤, 실행 디렉토리에 동일 파일이 있다면 덮어씌웁니다.
     */
    public CategoryRule() {
        loadDefaultRules();
        loadExternalRules();
    }

    /**
     * 클래스패스 내부 리소스 폴더로부터 기본 rules.properties를 로드합니다.
     */
    private void loadDefaultRules() {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("rules.properties")) {
            if (is != null) {
                loadFromStream(is);
            } else {
                loadHardcodedDefaults();
            }
        } catch (IOException e) {
            loadHardcodedDefaults();
        }
    }

    /**
     * 실행 경로(Working Directory) 내에 규칙 사전(rules.properties)이 존재하는 경우,
     * 이를 추가로 로드하여 기존 설정을 덮어쓰거나 새로운 규칙을 적재합니다.
     */
    private void loadExternalRules() {
        File externalFile = new File("rules.properties");
        if (externalFile.exists() && externalFile.isFile()) {
            try (FileInputStream fis = new FileInputStream(externalFile)) {
                loadFromStream(fis);
                System.out.println("[INFO] External rules loaded from rules.properties in working directory.");
            } catch (IOException e) {
                System.err.println("[WARN] Failed to load external rules.properties: " + e.getMessage());
            }
        }
    }

    /**
     * Properties 바이트 스트림을 UTF-8 인코딩 Reader로 감사서 파싱하고 매핑 목록을 채웁니다.
     *
     * @param is 대상 입력 스트림
     * @throws IOException 파싱 실패 시
     */
    private void loadFromStream(InputStream is) throws IOException {
        Properties props = new Properties();
        try (InputStreamReader isr = new InputStreamReader(is, "UTF-8")) {
            props.load(isr);
        }
        for (String key : props.stringPropertyNames()) {
            rules.put(key.trim(), props.getProperty(key).trim());
        }
    }

    /**
     * 규칙 사전 로드에 전면 실패하거나 파일이 유실되었을 경우를 대비한 하드코딩된 기본 정책 리스트입니다.
     */
    private void loadHardcodedDefaults() {
        rules.put("BadCredentialsException", "AUTH");
        rules.put("Login Failed", "AUTH");
        rules.put("Unauthorized", "AUTH");
        rules.put("SQLException", "DB");
        rules.put("SQLSyntaxErrorException", "DB");
        rules.put("Connection Pool", "DB");
        rules.put("ConnectException", "NETWORK");
        rules.put("SocketException", "NETWORK");
        rules.put("SocketTimeoutException", "EXTERNAL");
        rules.put("REST API 호출 실패", "EXTERNAL");
        rules.put("SOAP 호출 실패", "EXTERNAL");
        rules.put("FileNotFoundException", "FILE");
        rules.put("IOException", "FILE");
        rules.put("@Scheduled", "BATCH");
        rules.put("Batch Error", "BATCH");
        rules.put("OutOfMemoryError", "SYSTEM");
        rules.put("StackOverflowError", "SYSTEM");
    }

    /**
     * 등록된 규칙 맵을 반환합니다.
     *
     * @return 키워드-카테고리 맵
     */
    public Map<String, String> getRules() {
        return rules;
    }

    /**
     * 파싱된 예외타입명 또는 전체 로그 텍스트를 규칙 사전과 비교하여 카테고리명을 판별합니다.
     *
     * @param exceptionType  추출된 심플 예외 클래스 이름
     * @param textToSearch   전체 로그 헤더 및 상세 스택 트레이스 문자열
     * @return 판별된 카테고리 (예: DB, AUTH, BATCH 등). 매칭 결과가 없으면 UNKNOWN
     */
    public String classify(String exceptionType, String textToSearch) {
        // 1단계: 예외 클래스 명칭을 기반으로 맵핑 매칭 테스트
        if (exceptionType != null && !exceptionType.isEmpty()) {
            for (Map.Entry<String, String> entry : rules.entrySet()) {
                if (exceptionType.contains(entry.getKey())) {
                    return entry.getValue();
                }
            }
        }
        // 2단계: 로그 내용 전체(헤더 + StackTrace 내용)를 대소문자 구분 없이 순회 검색 매칭
        if (textToSearch != null && !textToSearch.isEmpty()) {
            for (Map.Entry<String, String> entry : rules.entrySet()) {
                if (containsIgnoreCase(textToSearch, entry.getKey())) {
                    return entry.getValue();
                }
            }
        }
        return "UNKNOWN";
    }

    /**
     * 문자열 내에 특정 검색 문자열이 대소문자 구분 없이 포함되어 있는지 여부를 빠르게 확인하는 헬퍼 메소드입니다.
     *
     * @param str       대상 원본 문자열
     * @param searchStr 찾고자 하는 검색 대상 문자열
     * @return 포함 여부
     */
    private boolean containsIgnoreCase(String str, String searchStr) {
        if (str == null || searchStr == null) return false;
        int len = searchStr.length();
        int max = str.length() - len;
        for (int i = 0; i <= max; i++) {
            if (str.regionMatches(true, i, searchStr, 0, len)) {
                return true;
            }
        }
        return false;
    }
}
