package com.example.config;

public final class AppConfig {
    private AppConfig() {}
    public static final String SPARK_MASTER = "local[*]";
    public static final String APP_NAME = "FluVaccinationML";
    public static final String DATA_URL = "https://ourworldindata.org/grapher/influenza-vaccination-rate-elderly-who-unicef.csv?v=1&csvType=full&useColumnShortNames=false";
}