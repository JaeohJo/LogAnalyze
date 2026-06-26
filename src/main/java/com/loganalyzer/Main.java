package com.loganalyzer;

import com.loganalyzer.analyzer.LogAnalyzer;
import com.loganalyzer.report.ReportGenerator;
import com.loganalyzer.rule.CategoryRule;
import java.io.File;
import java.io.IOException;

/**
 * 로그 분석기(Log Analyzer) 애플리케이션의 진입점(Main) 클래스입니다.
 * CLI 실행 시 입력받은 대상 경로(파일 혹은 디렉토리)를 분석해 통계를 산출하고 report.txt 파일을 생성합니다.
 */
public class Main {

    /**
     * 애플리케이션 메인 실행 메소드입니다.
     *
     * @param args CLI 입력 파라미터 배열
     *             - args[0]: 분석 대상 로그 파일 경로 또는 폴더 경로 (필수)
     *               * 예시 1 (단일 파일): java -jar LogAnalyzer.jar app.log (또는 /var/log/tomcat/catalina.out)
     *               * 예시 2 (디렉토리): java -jar LogAnalyzer.jar /logs/ (폴더 내의 모든 일반 로그 파일을 병합 분석)
     */
    public static void main(String[] args) {
        // 1. CLI 실행 인자값 누락 여부 검증
        if (args.length < 1) {
            printUsage();
            System.exit(1);
        }

        String path = args[0];
        File target = new File(path);

        // 2. 대상 파일/디렉토리 존재 유무 검증
        if (!target.exists()) {
            System.err.println("Error: Input File Path not found - " + target.getAbsolutePath());
            System.exit(1);
        }

        System.out.println("Log Analyzer starting...");
        System.out.println("Target: " + target.getAbsolutePath());

        // 3. 분류 규칙 파일 로드 및 분석 오케스트레이터 초기화
        CategoryRule categoryRule = new CategoryRule();
        LogAnalyzer analyzer = new LogAnalyzer(categoryRule);

        long startTime = System.currentTimeMillis();

        try {
            // 4. 단일 파일 또는 디렉토리 분기 분석 실행
            if (target.isDirectory()) {
                analyzeDirectory(target, analyzer);
            } else {
                analyzeFile(target, analyzer);
            }

            long endTime = System.currentTimeMillis();
            System.out.println("Analysis completed in " + (endTime - startTime) + " ms.");

            // 5. 분석 완료 후 파일 리포트 생성 (콘솔 리포트는 제외)
            ReportGenerator reportGenerator = new ReportGenerator();
            
            // 대상 원본 명칭을 기반으로 [원본파일명/폴더명]_report.txt 및 _report.html 생성
            String baseReportName = target.getName();
            if (baseReportName.trim().isEmpty() || baseReportName.equals("/")) {
                baseReportName = "log_analysis";
            }
            String txtReportName = baseReportName + "_report.txt";
            String htmlReportName = baseReportName + "_report.html";

            File txtReportFile = new File(txtReportName);
            File htmlReportFile = new File(htmlReportName);

            System.out.println("Generating report (TXT) to: " + txtReportFile.getAbsolutePath());
            reportGenerator.generate(analyzer.getResult(), txtReportFile);

            System.out.println("Generating report (HTML) to: " + htmlReportFile.getAbsolutePath());
            reportGenerator.generateHtml(analyzer.getResult(), htmlReportFile);

        } catch (Exception e) {
            System.err.println("Error during analysis: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    /**
     * 지정된 디렉토리 내부에 위치한 모든 파일들을 순회하며 일괄 분석 처리를 호출합니다.
     *
     * @param directory 대상 디렉토리 객체
     * @param analyzer  로그 분석기 인스턴스
     * @throws IOException 입출력 예외 발생 시
     */
    private static void analyzeDirectory(File directory, LogAnalyzer analyzer) throws IOException {
        File[] files = directory.listFiles();
        if (files == null || files.length == 0) {
            System.out.println("[WARN] No files found in directory: " + directory.getAbsolutePath());
            return;
        }

        int count = 0;
        for (File file : files) {
            // 숨김 파일 및 서브 디렉토리를 제외하고 순수 파일인 경우만 분석 진행
            if (file.isFile() && !file.isHidden()) {
                analyzeFile(file, analyzer);
                count++;
            }
        }
        System.out.println("Analyzed " + count + " file(s) in directory.");
    }

    /**
     * 단일 로그 파일의 스트리밍 분석을 수행합니다.
     *
     * @param file     대상 로그 파일 객체
     * @param analyzer 로그 분석기 인스턴스
     * @throws IOException 입출력 예외 발생 시
     */
    private static void analyzeFile(File file, LogAnalyzer analyzer) throws IOException {
        System.out.println("Analyzing file: " + file.getName() + " (" + (file.length() / (1024 * 1024)) + " MB)");
        analyzer.analyzeFile(file);
    }

    /**
     * CLI 실행 옵션 및 입력을 돕기 위한 예시를 콘솔(sout)에 출력합니다.
     */
    private static void printUsage() {
        System.out.println("Usage: java -jar LogAnalyzer.jar [로그파일 또는 로그디렉토리]");
        System.out.println("\n[실행 예시 목록]");
        System.out.println("  1. 상대 경로의 단일 파일 분석:");
        System.out.println("     java -jar LogAnalyzer.jar app.log");
        System.out.println("  2. 절대 경로의 단일 파일 분석:");
        System.out.println("     java -jar LogAnalyzer.jar /var/log/tomcat/catalina.out");
        System.out.println("  3. 상대 경로의 디렉토리 스캔 (폴더 내의 모든 로그 파일 수집 및 병합 분석):");
        System.out.println("     java -jar LogAnalyzer.jar my_logs/");
        System.out.println("  4. 절대 경로의 디렉토리 스캔 (폴더 내의 모든 로그 파일 수집 및 병합 분석):");
        System.out.println("     java -jar LogAnalyzer.jar /logs/");
        System.out.println("  5. 동적 맵핑 규칙 적용 오버라이드:");
        System.out.println("     실행 위치(Working Directory) 경로에 'rules.properties' 파일을 만들고 규칙을 적어두면");
        System.out.println("     재컴파일 없이 사용자가 조정한 장애 분류 규칙이 우선 탑재되어 분석에 반영됩니다.");
    }
}
