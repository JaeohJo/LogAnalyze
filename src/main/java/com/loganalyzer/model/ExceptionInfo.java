package com.loganalyzer.model;

/**
 * 특정 예외(Exception) 클래스의 이름과 발생 누적 카운트를 보관하는 초경량 통계 모델 클래스입니다.
 */
public class ExceptionInfo {
    /** 예외 클래스명 */
    private final String name;
    /** 발생 누적 횟수 */
    private int count;

    /**
     * ExceptionInfo 생성자입니다. 기본 최초 발생 건수 1로 초기화합니다.
     *
     * @param name 예외 이름
     */
    public ExceptionInfo(String name) {
        this.name = name;
        this.count = 1;
    }

    public String getName() {
        return name;
    }

    public int getCount() {
        return count;
    }

    /**
     * 예외 발생 횟수를 1 증분시킵니다.
     */
    public void increment() {
        this.count++;
    }
}
