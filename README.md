# 대용량 로그 분석기 (Log Analyzer) 프로젝트 가이드

본 프로젝트는 메모리 제한(Heap 64MB 이하)이 엄격한 환경에서도 500MB 이상의 대용량 로그 파일을 고속으로 분석하고, 비즈니스 영역별 에러 분류(Category) 및 StackTrace 유형별 지능형 그룹화(Grouping)를 수행하는 고성능 자바 CLI 애플리케이션입니다.

---

## 📂 1. 시스템 구조 및 패키지 설계

본 프로젝트는 확장성과 유지보수 편의성을 높이기 위해 역할에 따라 명확하게 분리된 구조로 설계되었습니다.

### 🧱 1.1 모듈별 역할 정의
```
com.loganalyzer
 ├─ Main.java                     # CLI 애플리케이션 진입점 및 흐름 제어기
 ├─ analyzer
 ├─  ├─ LogReader.java            # BufferedReader 기반 스트리밍 로그 파일 파서
 ├─  ├─ LogAnalyzer.java          # 분석 라이프사이클 조율기 (Orchestrator)
 ├─  ├─ ExceptionAnalyzer.java    # 예외/상세 메시지/메서드 수준 위치 추출 엔진
 ├─  └─ CategoryAnalyzer.java     # 비즈니스 키워드 규칙 기반 카테고리 매퍼
 ├─ model
 ├─  ├─ LogEvent.java             # 개별 단일/멀티라인 로그 이벤트 데이터 모형
 ├─  ├─ ExceptionInfo.java        # 예외 통계 정보 모델
 ├─  ├─ StackTraceGroup.java      # 소스 라인 및 메서드 레벨 장애 그룹화 데이터 모형
 ├─  └─ AnalysisResult.java       # 분석 통계 총괄 저장소
 ├─ rule
 ├─  └─ CategoryRule.java         # Classpath 및 로컬 rules.properties 설정 관리자
 └─ report
     └─ ReportGenerator.java      # 요약 TXT 리포트 및 대화식 HTML 대시보드 생성기
```

### ⚙️ 1.2 전체 분석 프로세스 흐름 (Sequence)
```mermaid
sequenceDiagram
    participant M as Main
    participant LR as LogReader
    participant LA as LogAnalyzer
    participant EA as ExceptionAnalyzer
    participant CA as CategoryAnalyzer
    participant AR as AnalysisResult
    participant RG as ReportGenerator

    M->>LR: read(file, Callback)
    loop 줄 단위 스트리밍 (BufferedReader)
        LR->>LR: cleanJBossWrapper(line)
        LR->>LR: isLogHeader(line)
        Note over LR: 멀티라인(StackTrace 등) 조립
    end
    LR->>LA: onLogEvent(LogEvent)
    LA->>AR: incrementTotalLogCount()
    alt ERROR 로그 탐지 시
        LA->>EA: analyze(LogEvent)
        Note over EA: Exception 유형, 메시지, 상세 인자 및<br/>비즈니스 메소드 위치 추출
        LA->>CA: analyze(LogEvent)
        Note over CA: rules.properties 규칙 기반 매핑
        LA->>AR: addStackTraceOccurrence(...)
        Note over AR: SQL ID 및 실패 사유 기반<br/>로그 덤프 중복 필터링
    end
    M->>RG: generate(AnalysisResult, File)
    M->>RG: generateHtml(AnalysisResult, File)
```

---

## 🚀 2. 주요 핵심 기술 사양

### 💨 2.1 저메모리 스트리밍 (Stream Processing)
- `BufferedReader`와 `InputStreamReader`를 사용해 파일 전체를 메모리에 올리지 않고 줄 단위(`readLine()`)로 분석합니다.
- 예외 상황(StackTrace) 발생 시에만 해당 예외 프레임(몇 십 줄 규모)을 임시 메모리에 수집해 `LogEvent` 객체로 격리 조립하고, 분석이 끝나면 즉시 가비지 컬렉션(GC) 대상이 되도록 설계하여 **Heap 메모리 64MB 이하 환경에서도 1GB 이상의 무제한 로그 분석**이 가능합니다.

### 🛡️ 2.2 WAS 표준출력(stdout) 프리픽스 정제
- JBoss/WildFly 등의 WAS가 콘솔 표준출력(`System.out`) 내용을 강제로 래핑하여 생성하는 타임스탬프 접두사 패턴(`00:00:45,377 INFO [stdout] (ajp-112) ...`)을 정규식으로 실시간 감지하여 제거합니다.
- 이를 통해 래핑된 멀티라인 에러 로그도 원래의 순수한 예외 구조로 정규화되어 온전히 파싱됩니다.

### 🧠 2.3 스마트 StackTrace 메소드 식별 및 에러 인자 수집
- **비즈니스 에러 소스 코드 특정**: JDK 표준 라이브러리(`java.lang.*`, `java.util.*`) 및 스프링/아파치/톰캣 등 공통 프레임워크 클래스 프레임을 배제하고, 실제 오류를 유발한 **최초의 사용자 애플리케이션 클래스 및 호출 메서드 위치**를 찾아 표시합니다.
  - *출력 예시*: `filters.CORSFilter.doFilter (CORSFilter.java:22)`
- **에러 전달인자 역추적**: `BindException` 등에서 예외 헤더 하위 라인에 동적으로 담겨 출력되는 상세 바인딩 거부 데이터(`rejected value [화학물질관리법]`)를 유실하지 않고 파싱하여 `Exception Message`에 통합 수집합니다.

### 🧼 2.4 SQL ID 및 발생 사유 기반 지능형 예시 필터링
- 에러 로그 샘플을 수집할 때, SQL 주석 형태로 포함된 SQL ID(예: `/* lumOpenApi-SQL.insertCoUseSrvErr */`)를 감지합니다.
- **SQL ID가 같고 실패 원인(Exception이 발생한 원인 메시지)도 동일**하다면 리포트에 중복 등록되지 않게 하나만 남겨 여과합니다.
- 만약 **SQL ID가 같더라도 실패 원인이 다르면 각각 별개로 리포트에 기록**하여 디버깅에 누락이 없게 처리합니다.

---

## ⚙️ 3. 사용자 동적 카테고리 매핑 규칙 (`rules.properties`)

애플리케이션은 기본 규칙을 내장하고 있으며, 컴파일 없이 동적으로 분석 방식을 수정할 수 있도록 외부 오버라이딩을 지원합니다.

### 3.1 로드 우선순위
1. **외부 설정 (1순위)**: 작업 경로(Working Directory)에 `rules.properties` 파일이 존재할 경우 자동으로 탑재하여 우선 적용합니다. (운영 중 동적 수정 가능, UTF-8 인코딩 필수)
2. **내장 설정 (2순위)**: 외부 파일이 없을 경우 Classpath 내부(`src/main/resources/rules.properties`)에 패키징된 기본 규칙을 로드합니다.

### 3.2 설정 작성 문법
설정 파일은 `[감지 키워드/예외클래스명]=[카테고리명]` 형식으로 작성합니다. 키워드에 공백이 포함될 경우 역슬래시(`\ `)를 이용해 이스케이프 처리해야 하며, 인코딩 깨짐을 원천 방지하기 위해 한글은 유니코드 이스케이프 시퀀스로 변환해 작성하는 것을 권장합니다.

```properties
# [감지 키워드/예외클래스명]=[카테고리명]
BadCredentialsException=AUTH
Login\ Failed=AUTH

SQLException=DB
Connection\ Pool=DB

# 유니코드 적용 권장 ("호출 실패" -> \uD638\uCD9C\ \uC2E4\uD328)
REST\ API\ \uD638\uCD9C\ \uC2E4\uD328=EXTERNAL
SOAP\ \uD638\uCD9C\ \uC2E4\uD328=EXTERNAL
```

---

## 📊 4. 분석 리포트 활용 가이드

분석을 완료하면 두 종류의 리포트가 한꺼번에 생성되어 목적에 맞춰 사용할 수 있습니다.

### 📄 4.1 텍스트 리포트 (`[원본파일명]_report.txt`)
터미널 환경이나 CLI 에디터에서 빠르게 확인하기 좋은 텍스트 전용 보고서입니다.
- **아스키 그래픽 테이블**: 기본 통계, 카테고리별 누계, Exception 랭킹을 정렬된 테이블 구도로 제공하여 줄 흐트러짐이 없습니다.
- **카드형 프레임 레이아웃**: StackTrace 그룹마다 명확하게 구분해주는 테두리선(`┌`, `│`, `├`, `└`)을 입히고, 원본 로그 예시 출력 시에도 왼쪽에 줄맞춤 테두리(`│   `)를 붙여 리포트의 완성도를 높였습니다.

### 🌐 4.2 대화식 HTML 대시보드 (`[원본파일명]_report.html`)
현대적인 어두운 테마(Dark Slate Theme)를 바탕으로 풍부한 시각적 효과를 자랑하는 웹 보고서입니다.
- **카드 대시보드**: 총 건수 및 에러/경고 발생 수가 큰 폰트와 컬러 태그로 강조 표시됩니다.
- **장애 항목 아코디언(Accordion)**: 상세 장애 그룹이 접이식 카드로 표현되어 헤더를 누르면 슬라이딩 애니메이션과 함께 상세 정보가 펼쳐집니다.
- **실시간 검색 기능**: 상단 검색창에 에러 클래스나 메서드 위치 일부를 입력하면 해당하는 오류 카드만 실시간으로 즉시 필터링됩니다.
- **오프라인 동작**: CSS/Vanilla JS가 단일 파일 내에 인라인으로 구현되어 외부 인터넷 연결이 제한된 환경에서도 바로 열어 볼 수 있습니다. (HTML 내 원본 로그는 스택 트레이스 없이 본문만 깔끔하게 1개만 요약 노출됩니다.)

---

## 🛠️ 5. 빌드 및 실행 방법

### 5.1 프로젝트 빌드 (JAR 빌드 방법)
본 프로젝트는 Maven을 사용하여 독립형 실행 JAR 파일로 빌드됩니다. 아래 명령어를 프로젝트 루트 디렉토리에서 실행하십시오:
```bash
mvn clean package
```
* **빌드 상세 과정**:
  1. `mvn clean`을 통해 이전 빌드 산출물인 `target/` 디렉토리를 완전히 비웁니다.
  2. `src/main/resources/rules.properties`를 클래스패스 리소스로 자동 패키징합니다.
  3. 모든 자바 소스 코드를 Java 1.7 버전 타겟으로 컴파일합니다.
  4. 컴파일된 결과와 메인 클래스 정보(`com.loganalyzer.Main`)를 담아 단독 실행 가능한 **`target/LogAnalyzer.jar`** 파일을 빌드합니다.

### 5.2 실행 및 검증 방법 (테스트 방법)
애플리케이션이 대용량 로그 파일을 저메모리로 안정적이고 신속하게 처리하는지 검증하는 방법입니다.

#### 1) 기본 분석 테스트 (단일 파일)
빌드된 JAR을 사용하여 로컬에 있는 대용량 로그 파일을 아래 명령어로 분석합니다:
```bash
java -jar target/LogAnalyzer.jar server.log.2026-06-24
```
*실행 시 콘솔에 아래와 같이 분석 시간 및 생성된 리포트 경로가 출력됩니다:*
```text
Log Analyzer starting...
Target: /Users/jaeoh/ToyProject/LogAnalyze/server.log.2026-06-24
Analyzing file: server.log.2026-06-24 (804 MB)
Analysis completed in 4956 ms.
Generating report (TXT) to: /Users/jaeoh/ToyProject/LogAnalyze/server.log.2026-06-24_report.txt
Generating report (HTML) to: /Users/jaeoh/ToyProject/LogAnalyze/server.log.2026-06-24_report.html
```

#### 2) 디렉토리 병합 분석 테스트
여러 개의 로그 파일이 포함된 디렉토리 자체를 인자로 던져 일괄 병합 통계가 잡히는지 검증합니다:
```bash
java -jar target/LogAnalyzer.jar /var/log/app/
```

#### 3) 메모리 제약 환경 검증 (저메모리 스트리밍 스트레스 테스트)
프로그램이 가비지 컬렉션(GC) 친화적이며 힙(Heap) 메모리를 적게 차지하는지 엄격하게 입증하기 위해 JVM 최대 힙 크기를 강력하게 제한하여 테스트합니다:
```bash
# 최대 힙 메모리를 32MB로 축소 제한한 상태에서 800MB 이상의 대용량 로그를 분석
java -Xmx32m -jar target/LogAnalyzer.jar server.log.2026-06-24
```
* `java.lang.OutOfMemoryError` 발생 없이 약 5초 내외로 전체 스트리밍 파싱을 성공적으로 마치면 프로그램이 저메모리 요구사항을 완벽히 충족함을 나타냅니다.

#### 4) 최종 리포트 출력 파일 확인
분석이 끝나면 분석 대상 파일과 동일 경로에 아래 두 파일이 새로 생성됩니다:
1. **텍스트 리포트 (`[파일명]_report.txt`)**: 아스키 그래픽 프레임 테두리(`┌`, `│`, `└`)와 줄 간격이 틀어지지 않고 깔끔하게 표기되는지 확인합니다.
2. **HTML 대시보드 (`[파일명]_report.html`)**: 브라우저에서 실행한 후 상단 검색창에 키워드를 입력해 실시간 매칭이 되는지 확인하고, 아코디언 컴포넌트를 클릭하여 펼침/접힘이 잘 동작하는지 확인합니다.

### 5.3 Java 1.7 호환성 제약사항
본 프로젝트는 **Java 7 이상** 버전이면 모두 동작할 수 있도록 하위 호환성을 유지하여 개발되었습니다.
- Diamond Operator (`<>`)의 익명 내부 클래스 사용 배제 및 컴파일러 Target `1.7` 호환.
- 람다식(Lambda), 스트림 API(Java 8+) 및 JDK 8 이상 전용 컬렉션 메소드 미사용.
