package com.example;
import com.example.config.AppConfig;
import com.example.loader.DataLoader;
import com.example.ml.VaccinationClassifier;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;

public class FluMlApp {

    public static void main(String[] args) throws Exception {
        //Отключаем логи
        System.setProperty("log4j.configurationFile", "log4j2.properties");

        SparkSession spark = SparkSession.builder()
                .appName(AppConfig.APP_NAME)
                .master(AppConfig.SPARK_MASTER)
                .config("spark.ui.enabled", "false")
                .getOrCreate();
        
        //Отключение логов Spark
        spark.sparkContext().setLogLevel("OFF");

        try {
            System.out.println("=== ЛАБОРАТОРНАЯ РАБОТА 3: МАШИННОЕ ОБУЧЕНИЕ (ЛОГИСТИЧЕСКАЯ РЕГРЕССИЯ) ===");
            
            System.out.println("\nЗагрузка набора данных...");
            Dataset<Row> df = DataLoader.loadData(spark);
            System.out.println("Исходное количество записей: " + df.count());

            VaccinationClassifier.trainAndEvaluate(df);

        } finally {
            spark.stop();
        }
    }
}