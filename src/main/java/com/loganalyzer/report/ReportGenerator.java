package com.loganalyzer.report;

import com.loganalyzer.model.AnalysisResult;
import com.loganalyzer.model.StackTraceGroup;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 로그 분석 결과를 가독성 있는 텍스트 리포트 파일로 만들거나, 콘솔 창에 출력해 주는 리포트 생성 클래스입니다.
 */
public class ReportGenerator {
    /** 리포트 포맷 구분선 */
    private static final String LINE_SEPARATOR = "================================";

    /**
     * 분석 결과를 물리 텍스트 파일(report.txt 등)로 내보냅니다.
     *
     * @param result      집계된 최종 분석 데이터 결과 객체
     * @param outputFile  저장할 출력 파일 객체
     * @throws IOException 파일 쓰기 중 오류 발생 시
     */
    public void generate(AnalysisResult result, File outputFile) throws IOException {
        try (PrintWriter writer = new PrintWriter(new BufferedWriter(new FileWriter(outputFile)))) {
            writeReport(result, writer);
        }
    }

    /**
     * 리포트 템플릿 양식에 맞춰 파일 혹은 콘솔 라이터에 텍스트를 출력합니다.
     *
     * @param result 집계된 최종 분석 데이터 결과 객체
     * @param writer 출력 스트림 라이터
     */
    private void writeReport(AnalysisResult result, PrintWriter writer) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);

        // 1. 기본 전체 통계 출력
        writer.println("┌────────────────────────────────────────────────────────┐");
        writer.println("│                   로그 분석 결과 리포트                │");
        writer.println("└────────────────────────────────────────────────────────┘");
        writer.println();
        writer.println("■ 기본 통계 정보");
        writer.println("--------------------------------------------------");
        writer.println("  - 총 로그 수   : " + nf.format(result.getTotalLogCount()) + " 건");
        
        Long errorCount = result.getLevelCounts().get("ERROR");
        writer.println("  - ERROR 로그 수 : " + nf.format(errorCount == null ? 0 : errorCount) + " 건");
        
        Long warnCount = result.getLevelCounts().get("WARN");
        writer.println("  - WARN 로그 수  : " + nf.format(warnCount == null ? 0 : warnCount) + " 건");
        writer.println("--------------------------------------------------");
        writer.println();

        // 2. 카테고리별 분해 통계 (내림차순 정렬)
        writer.println("■ 업무 분류별 카테고리 통계");
        writer.println("--------------------------------------------------");
        writer.println(String.format("  %-25s | %s", "카테고리 명", "발생 건수"));
        writer.println("--------------------------------------------------");
        List<Map.Entry<String, Long>> sortedCategories = new ArrayList<>(result.getCategoryCounts().entrySet());
        Collections.sort(sortedCategories, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> o1, Map.Entry<String, Long> o2) {
                return o2.getValue().compareTo(o1.getValue());
            }
        });
        for (Map.Entry<String, Long> entry : sortedCategories) {
            writer.println(String.format("  %-25s | %s 건", entry.getKey(), nf.format(entry.getValue())));
        }
        writer.println("--------------------------------------------------");
        writer.println();

        // 3. 예외명 별 빈도 통계 (내림차순 정렬)
        writer.println("■ 예외(Exception) 유형별 빈도 통계");
        writer.println("--------------------------------------------------");
        writer.println(String.format("  %-35s | %s", "예외 클래스 명", "발생 건수"));
        writer.println("--------------------------------------------------");
        List<Map.Entry<String, Long>> sortedExceptions = new ArrayList<>(result.getExceptionCounts().entrySet());
        Collections.sort(sortedExceptions, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> o1, Map.Entry<String, Long> o2) {
                return o2.getValue().compareTo(o1.getValue());
            }
        });
        for (Map.Entry<String, Long> entry : sortedExceptions) {
            writer.println(String.format("  %-35s | %s 건", entry.getKey(), nf.format(entry.getValue())));
        }
        writer.println("--------------------------------------------------");
        writer.println();

        // 4. 예외+발생 소스코드 라인별 상세 그룹 정보 출력 (빈도순 내림차순 정렬)
        writer.println("■ 상세 장애 탐지 분석 (StackTrace Grouping)");
        writer.println("--------------------------------------------------");
        List<StackTraceGroup> groups = new ArrayList<>(result.getStackTraceGroups().values());
        Collections.sort(groups, new Comparator<StackTraceGroup>() {
            @Override
            public int compare(StackTraceGroup o1, StackTraceGroup o2) {
                return Integer.compare(o2.getCount(), o1.getCount());
            }
        });
        for (StackTraceGroup group : groups) {
            writer.println("┌──────────────────────────────────────────────────────────────────────────────┐");
            writer.println("│ [오류 발생 요약] ");
            writer.println("│  - 예외 유형 : " + group.getExceptionType());
            writer.println("│  - 발생 위치 : " + group.getLocation());
            writer.println("│  - 발생 건수 : " + nf.format(group.getCount()) + " 건");
            writer.println("├──────────────────────────────────────────────────────────────────────────────┤");

            writer.println("│ [발생 원인 (Exception Message)]");
            for (String reason : group.getReasons()) {
                writer.println("│   - " + reason);
            }

            writer.println("│");
            writer.println("│ [실행 맥락 / 인자 (Context / Message)]");
            for (String context : group.getContexts()) {
                writer.println("│   - " + context);
            }

            if (!group.getRawLogExamples().isEmpty()) {
                writer.println("│");
                writer.println("│ [대상 로그 예시 (Raw Log Sample - StackTrace 제외)]");
                for (int i = 0; i < group.getRawLogExamples().size(); i++) {
                    String rawLog = group.getRawLogExamples().get(i);
                    String[] lines = rawLog.split("\n");
                    for (String line : lines) {
                        writer.println("│   " + line);
                    }
                    if (i < group.getRawLogExamples().size() - 1) {
                        writer.println("│   - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - - -");
                    }
                }
            }

            writer.println("└──────────────────────────────────────────────────────────────────────────────┘");
            writer.println();
        }
    }

    /**
     * 분석 결과를 대화식 HTML 파일로 내보냅니다.
     *
     * @param result      집계된 최종 분석 데이터 결과 객체
     * @param outputFile  저장할 출력 파일 객체
     * @throws IOException 파일 쓰기 중 오류 발생 시
     */
    public void generateHtml(AnalysisResult result, File outputFile) throws IOException {
        try (PrintWriter writer = new PrintWriter(new BufferedWriter(new FileWriter(outputFile)))) {
            writeHtmlReport(result, writer);
        }
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#x27;");
    }

    private void writeHtmlReport(AnalysisResult result, PrintWriter writer) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);

        Long errorCount = result.getLevelCounts().get("ERROR");
        Long warnCount = result.getLevelCounts().get("WARN");

        List<Map.Entry<String, Long>> sortedCategories = new ArrayList<>(result.getCategoryCounts().entrySet());
        Collections.sort(sortedCategories, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> o1, Map.Entry<String, Long> o2) {
                return o2.getValue().compareTo(o1.getValue());
            }
        });

        List<Map.Entry<String, Long>> sortedExceptions = new ArrayList<>(result.getExceptionCounts().entrySet());
        Collections.sort(sortedExceptions, new Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> o1, Map.Entry<String, Long> o2) {
                return o2.getValue().compareTo(o1.getValue());
            }
        });

        List<StackTraceGroup> groups = new ArrayList<>(result.getStackTraceGroups().values());
        Collections.sort(groups, new Comparator<StackTraceGroup>() {
            @Override
            public int compare(StackTraceGroup o1, StackTraceGroup o2) {
                return Integer.compare(o2.getCount(), o1.getCount());
            }
        });

        writer.println("<!DOCTYPE html>");
        writer.println("<html lang=\"ko\">");
        writer.println("<head>");
        writer.println("    <meta charset=\"UTF-8\">");
        writer.println("    <title>로그 분석 결과 리포트</title>");
        writer.println("    <style>");
        writer.println("        :root {");
        writer.println("            --bg-color: #0f172a;");
        writer.println("            --card-bg: #1e293b;");
        writer.println("            --text-primary: #f8fafc;");
        writer.println("            --text-secondary: #94a3b8;");
        writer.println("            --primary: #3b82f6;");
        writer.println("            --border: #334155;");
        writer.println("            --error: #ef4444;");
        writer.println("            --warn: #f59e0b;");
        writer.println("            --info: #10b981;");
        writer.println("            --font: -apple-system, BlinkMacSystemFont, \"Segoe UI\", Roboto, Helvetica, Arial, sans-serif;");
        writer.println("        }");
        writer.println("        body {");
        writer.println("            background-color: var(--bg-color);");
        writer.println("            color: var(--text-primary);");
        writer.println("            font-family: var(--font);");
        writer.println("            margin: 0;");
        writer.println("            padding: 2rem;");
        writer.println("            line-height: 1.5;");
        writer.println("        }");
        writer.println("        .container {");
        writer.println("            max-width: 1200px;");
        writer.println("            margin: 0 auto;");
        writer.println("        }");
        writer.println("        .header {");
        writer.println("            margin-bottom: 2.5rem;");
        writer.println("            border-bottom: 1px solid var(--border);");
        writer.println("            padding-bottom: 1.5rem;");
        writer.println("            display: flex;");
        writer.println("            justify-content: space-between;");
        writer.println("            align-items: center;");
        writer.println("        }");
        writer.println("        .header h1 {");
        writer.println("            margin: 0;");
        writer.println("            font-size: 2rem;");
        writer.println("            font-weight: 800;");
        writer.println("            background: linear-gradient(to right, #60a5fa, #3b82f6);");
        writer.println("            -webkit-background-clip: text;");
        writer.println("            -webkit-text-fill-color: transparent;");
        writer.println("        }");
        writer.println("        .summary-grid {");
        writer.println("            display: grid;");
        writer.println("            grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));");
        writer.println("            gap: 1.5rem;");
        writer.println("            margin-bottom: 2.5rem;");
        writer.println("        }");
        writer.println("        .card {");
        writer.println("            background-color: var(--card-bg);");
        writer.println("            border: 1px solid var(--border);");
        writer.println("            border-radius: 12px;");
        writer.println("            padding: 1.5rem;");
        writer.println("            box-shadow: 0 4px 6px -1px rgba(0,0,0,0.1), 0 2px 4px -1px rgba(0,0,0,0.06);");
        writer.println("        }");
        writer.println("        .card-title {");
        writer.println("            font-size: 0.85rem;");
        writer.println("            font-weight: 700;");
        writer.println("            color: var(--text-secondary);");
        writer.println("            text-transform: uppercase;");
        writer.println("            letter-spacing: 0.05em;");
        writer.println("            margin-bottom: 0.75rem;");
        writer.println("        }");
        writer.println("        .card-value {");
        writer.println("            font-size: 2.5rem;");
        writer.println("            font-weight: 800;");
        writer.println("            color: #f8fafc;");
        writer.println("        }");
        writer.println("        .card-value.error { color: var(--error); }");
        writer.println("        .card-value.warn { color: var(--warn); }");
        writer.println("        .two-column {");
        writer.println("            display: grid;");
        writer.println("            grid-template-columns: 1fr 1.2fr;");
        writer.println("            gap: 1.5rem;");
        writer.println("            margin-bottom: 2.5rem;");
        writer.println("        }");
        writer.println("        @media (max-width: 900px) {");
        writer.println("            .two-column { grid-template-columns: 1fr; }");
        writer.println("        }");
        writer.println("        .section-title {");
        writer.println("            font-size: 1.25rem;");
        writer.println("            font-weight: 700;");
        writer.println("            margin-bottom: 1.25rem;");
        writer.println("            color: #f8fafc;");
        writer.println("            display: flex;");
        writer.println("            align-items: center;");
        writer.println("            gap: 0.5rem;");
        writer.println("        }");
        writer.println("        table {");
        writer.println("            width: 100%;");
        writer.println("            border-collapse: collapse;");
        writer.println("        }");
        writer.println("        th, td {");
        writer.println("            text-align: left;");
        writer.println("            padding: 0.875rem 1.25rem;");
        writer.println("            border-bottom: 1px solid var(--border);");
        writer.println("        }");
        writer.println("        th {");
        writer.println("            font-weight: 700;");
        writer.println("            color: var(--text-secondary);");
        writer.println("            background-color: #1e293b;");
        writer.println("            font-size: 0.85rem;");
        writer.println("            text-transform: uppercase;");
        writer.println("            letter-spacing: 0.05em;");
        writer.println("        }");
        writer.println("        td {");
        writer.println("            font-size: 0.95rem;");
        writer.println("        }");
        writer.println("        .search-container {");
        writer.println("            margin-bottom: 1.5rem;");
        writer.println("        }");
        writer.println("        .search-input {");
        writer.println("            width: 100%;");
        writer.println("            box-sizing: border-box;");
        writer.println("            padding: 1rem 1.25rem;");
        writer.println("            background-color: var(--card-bg);");
        writer.println("            border: 1px solid var(--border);");
        writer.println("            border-radius: 8px;");
        writer.println("            color: var(--text-primary);");
        writer.println("            font-size: 1rem;");
        writer.println("            outline: none;");
        writer.println("            transition: border-color 0.2s, box-shadow 0.2s;");
        writer.println("        }");
        writer.println("        .search-input:focus {");
        writer.println("            border-color: var(--primary);");
        writer.println("            box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.25);");
        writer.println("        }");
        writer.println("        .accordion-list {");
        writer.println("            display: flex;");
        writer.println("            flex-direction: column;");
        writer.println("            gap: 1rem;");
        writer.println("        }");
        writer.println("        .accordion-item {");
        writer.println("            background-color: var(--card-bg);");
        writer.println("            border: 1px solid var(--border);");
        writer.println("            border-radius: 10px;");
        writer.println("            overflow: hidden;");
        writer.println("            transition: border-color 0.2s;");
        writer.println("        }");
        writer.println("        .accordion-item:hover {");
        writer.println("            border-color: #475569;");
        writer.println("        }");
        writer.println("        .accordion-header {");
        writer.println("            padding: 1.25rem 1.5rem;");
        writer.println("            cursor: pointer;");
        writer.println("            display: flex;");
        writer.println("            justify-content: space-between;");
        writer.println("            align-items: center;");
        writer.println("            user-select: none;");
        writer.println("            transition: background-color 0.2s;");
        writer.println("        }");
        writer.println("        .accordion-header:hover {");
        writer.println("            background-color: #1e293b;");
        writer.println("        }");
        writer.println("        .accordion-title-box {");
        writer.println("            display: flex;");
        writer.println("            flex-direction: column;");
        writer.println("            gap: 0.35rem;");
        writer.println("        }");
        writer.println("        .exception-name {");
        writer.println("            font-size: 1.15rem;");
        writer.println("            font-weight: 800;");
        writer.println("            color: #3b82f6;");
        writer.println("        }");
        writer.println("        .exception-location {");
        writer.println("            font-size: 0.9rem;");
        writer.println("            font-family: Consolas, Monaco, monospace;");
        writer.println("            color: var(--text-secondary);");
        writer.println("        }");
        writer.println("        .occurrence-badge {");
        writer.println("            background-color: rgba(239, 68, 68, 0.15);");
        writer.println("            color: var(--error);");
        writer.println("            font-weight: 700;");
        writer.println("            padding: 0.35rem 0.85rem;");
        writer.println("            border-radius: 9999px;");
        writer.println("            font-size: 0.85rem;");
        writer.println("            border: 1px solid rgba(239, 68, 68, 0.3);");
        writer.println("        }");
        writer.println("        .accordion-content {");
        writer.println("            display: none;");
        writer.println("            padding: 1.5rem;");
        writer.println("            border-top: 1px solid var(--border);");
        writer.println("            background-color: #0f172a;");
        writer.println("        }");
        writer.println("        .section-sub {");
        writer.println("            font-weight: 700;");
        writer.println("            font-size: 0.85rem;");
        writer.println("            color: var(--text-secondary);");
        writer.println("            margin-top: 1.25rem;");
        writer.println("            margin-bottom: 0.6rem;");
        writer.println("            text-transform: uppercase;");
        writer.println("            letter-spacing: 0.05em;");
        writer.println("        }");
        writer.println("        .list-item {");
        writer.println("            margin: 0.35rem 0;");
        writer.println("            padding: 0.6rem 0.85rem;");
        writer.println("            background: #1e293b;");
        writer.println("            border: 1px solid var(--border);");
        writer.println("            border-radius: 6px;");
        writer.println("            font-family: Consolas, Monaco, monospace;");
        writer.println("            font-size: 0.9rem;");
        writer.println("            color: #cbd5e1;");
        writer.println("            white-space: pre-wrap;");
        writer.println("            word-break: break-all;");
        writer.println("        }");
        writer.println("        .raw-log-block {");
        writer.println("            background-color: #020617;");
        writer.println("            color: #94a3b8;");
        writer.println("            font-family: Consolas, Monaco, monospace;");
        writer.println("            padding: 1.25rem;");
        writer.println("            border-radius: 8px;");
        writer.println("            overflow-x: auto;");
        writer.println("            white-space: pre;");
        writer.println("            font-size: 0.85rem;");
        writer.println("            margin-top: 0.6rem;");
        writer.println("            border: 1px solid var(--border);");
        writer.println("            line-height: 1.6;");
        writer.println("        }");
        writer.println("        .raw-log-separator {");
        writer.println("            color: #475569;");
        writer.println("            margin: 1.25rem 0;");
        writer.println("            border-top: 1px dashed #334155;");
        writer.println("            padding-top: 0.6rem;");
        writer.println("        }");
        writer.println("        .arrow {");
        writer.println("            color: var(--text-secondary);");
        writer.println("            font-size: 0.8rem;");
        writer.println("            margin-left: 1rem;");
        writer.println("            transition: transform 0.2s;");
        writer.println("        }");
        writer.println("    </style>");
        writer.println("</head>");
        writer.println("<body>");
        writer.println("    <div class=\"container\">");
        writer.println("        <header class=\"header\">");
        writer.println("            <h1>로그 분석 리포트 대시보드</h1>");
        writer.println("        </header>");
        writer.println("        <div class=\"summary-grid\">");
        writer.println("            <div class=\"card\">");
        writer.println("                <div class=\"card-title\">총 로그 수</div>");
        writer.println("                <div class=\"card-value\">" + nf.format(result.getTotalLogCount()) + "</div>");
        writer.println("            </div>");
        writer.println("            <div class=\"card\">");
        writer.println("                <div class=\"card-title\">ERROR 수</div>");
        writer.println("                <div class=\"card-value error\">" + nf.format(errorCount == null ? 0 : errorCount) + "</div>");
        writer.println("            </div>");
        writer.println("            <div class=\"card\">");
        writer.println("                <div class=\"card-title\">WARN 수</div>");
        writer.println("                <div class=\"card-value warn\">" + nf.format(warnCount == null ? 0 : warnCount) + "</div>");
        writer.println("            </div>");
        writer.println("        </div>");
        writer.println("        <div class=\"two-column\">");
        writer.println("            <div class=\"card\">");
        writer.println("                <div class=\"section-title\">[카테고리 분류 통계]</div>");
        writer.println("                <table>");
        writer.println("                    <thead>");
        writer.println("                        <tr><th>카테고리</th><th>발생 빈도</th></tr>");
        writer.println("                    </thead>");
        writer.println("                    <tbody>");
        for (Map.Entry<String, Long> entry : sortedCategories) {
            writer.println("                        <tr><td>" + escapeHtml(entry.getKey()) + "</td><td>" + nf.format(entry.getValue()) + " 건</td></tr>");
        }
        writer.println("                    </tbody>");
        writer.println("                </table>");
        writer.println("            </div>");
        writer.println("            <div class=\"card\">");
        writer.println("                <div class=\"section-title\">[예외 유형 빈도 통계]</div>");
        writer.println("                <table>");
        writer.println("                    <thead>");
        writer.println("                        <tr><th>Exception Type</th><th>발생 빈도</th></tr>");
        writer.println("                    </thead>");
        writer.println("                    <tbody>");
        for (Map.Entry<String, Long> entry : sortedExceptions) {
            writer.println("                        <tr><td>" + escapeHtml(entry.getKey()) + "</td><td>" + nf.format(entry.getValue()) + " 건</td></tr>");
        }
        writer.println("                    </tbody>");
        writer.println("                </table>");
        writer.println("            </div>");
        writer.println("        </div>");
        writer.println("        <div class=\"card\">");
        writer.println("            <div class=\"section-title\">[상세 장애 탐지 분석 (StackTrace Grouping)]</div>");
        writer.println("            <div class=\"search-container\">");
        writer.println("                <input type=\"text\" id=\"searchBox\" onkeyup=\"filterExceptions()\" class=\"search-input\" placeholder=\"예외명 또는 에러 위치로 검색... (예: BindException, CORSFilter)\">");
        writer.println("            </div>");
        writer.println("            <div class=\"accordion-list\">");
        for (StackTraceGroup group : groups) {
            writer.println("                <div class=\"accordion-item\">");
            writer.println("                    <div class=\"accordion-header\" onclick=\"toggleAccordion(this)\">");
            writer.println("                        <div class=\"accordion-title-box\">");
            writer.println("                            <div class=\"exception-name\">" + escapeHtml(group.getExceptionType()) + "</div>");
            writer.println("                            <div class=\"exception-location\">" + escapeHtml(group.getLocation()) + "</div>");
            writer.println("                        </div>");
            writer.println("                        <div>");
            writer.println("                            <span class=\"occurrence-badge\">발생 " + nf.format(group.getCount()) + " 건</span>");
            writer.println("                            <span class=\"arrow\">▼</span>");
            writer.println("                        </div>");
            writer.println("                    </div>");
            writer.println("                    <div class=\"accordion-content\">");
            writer.println("                        <div class=\"section-sub\">발생 원인 (Exception Message)</div>");
            for (String reason : group.getReasons()) {
                writer.println("                        <div class=\"list-item\">" + escapeHtml(reason) + "</div>");
            }
            writer.println("                        <div class=\"section-sub\">실행 맥락 / 인자 (Context / Message)</div>");
            for (String context : group.getContexts()) {
                writer.println("                        <div class=\"list-item\">" + escapeHtml(context) + "</div>");
            }
            if (!group.getRawLogExamples().isEmpty()) {
                writer.println("                        <div class=\"section-sub\">원본 로그 예시 (Raw Log Sample - StackTrace 제외)</div>");
                writer.println("                        <div class=\"raw-log-block\">");
                writer.print(escapeHtml(group.getRawLogExamples().get(0)));
                writer.println("                        </div>");
            }
            writer.println("                    </div>");
            writer.println("                </div>");
        }
        writer.println("            </div>");
        writer.println("        </div>");
        writer.println("    </div>");
        writer.println("    <script>");
        writer.println("        function toggleAccordion(header) {");
        writer.println("            const content = header.nextElementSibling;");
        writer.println("            const isOpen = content.style.display === 'block';");
        writer.println("            content.style.display = isOpen ? 'none' : 'block';");
        writer.println("            header.querySelector('.arrow').textContent = isOpen ? '▼' : '▲';");
        writer.println("        }");
        writer.println("        function filterExceptions() {");
        writer.println("            const query = document.getElementById('searchBox').value.toLowerCase();");
        writer.println("            const items = document.querySelectorAll('.accordion-item');");
        writer.println("            items.forEach(item => {");
        writer.println("                const title = item.querySelector('.exception-name').textContent.toLowerCase();");
        writer.println("                const location = item.querySelector('.exception-location').textContent.toLowerCase();");
        writer.println("                if (title.includes(query) || location.includes(query)) {");
        writer.println("                    item.style.display = 'block';");
        writer.println("                } else {");
        writer.println("                    item.style.display = 'none';");
        writer.println("                }");
        writer.println("            });");
        writer.println("        }");
        writer.println("    </script>");
        writer.println("</body>");
        writer.println("</html>");
    }
}
