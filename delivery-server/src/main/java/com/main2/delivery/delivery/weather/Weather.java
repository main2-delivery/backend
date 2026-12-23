package com.main2.delivery.delivery.weather;

// 날씨 (#127): 로봇 속도·배터리 소모에 곱하는 배수와 운행 중지 여부
// 배수는 시연에서 차이가 눈에 보이도록 잡은 값 (실제 로봇 측정값 아님)
public enum Weather {
    CLEAR("맑음", 1.0, 1.0, false),
    RAIN("비", 0.8, 1.2, false),       // 미끄러워 천천히, 모터 부하로 배터리 더 씀
    SNOW("눈", 0.6, 1.4, false),
    STORM("폭우·폭설", 0.5, 1.5, true); // 새 배차 중지. 이미 가는 로봇은 끝까지 감

    private final String label;
    private final double speedFactor;    // 속도 배수 (1보다 작으면 느려짐)
    private final double batteryFactor;  // 배터리 소모 배수 (1보다 크면 더 닳음)
    private final boolean haltsDispatch; // true면 새 배차를 하지 않음

    Weather(String label, double speedFactor, double batteryFactor, boolean haltsDispatch) {
        this.label = label;
        this.speedFactor = speedFactor;
        this.batteryFactor = batteryFactor;
        this.haltsDispatch = haltsDispatch;
    }

    public String label() {
        return label;
    }

    public double speedFactor() {
        return speedFactor;
    }

    public double batteryFactor() {
        return batteryFactor;
    }

    public boolean haltsDispatch() {
        return haltsDispatch;
    }
}
