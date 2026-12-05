package com.example.ml;
import org.apache.spark.api.java.function.MapFunction;
import org.apache.spark.ml.classification.LogisticRegression;
import org.apache.spark.ml.classification.LogisticRegressionModel;
import org.apache.spark.ml.evaluation.BinaryClassificationEvaluator;
import org.apache.spark.ml.evaluation.MulticlassClassificationEvaluator;
import org.apache.spark.ml.feature.OneHotEncoder;
import org.apache.spark.ml.feature.StringIndexer;
import org.apache.spark.ml.feature.VectorAssembler;
import org.apache.spark.mllib.evaluation.MulticlassMetrics;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import scala.Tuple2;

import static org.apache.spark.sql.functions.*;

public class VaccinationClassifier {

    public static void trainAndEvaluate(Dataset<Row> df) {
        System.out.println("\n--- ПОДГОТОВКА ДАННЫХ ДЛЯ МАШИННОГО ОБУЧЕНИЯ ---");
    
        String colRate = "Share of the target elderly population vaccinated against influenza";
        
        //1.создаем целевую переменную: 1.0, если вакцинация >= 50%, иначе 0.0
        Dataset<Row> preparedDf = df.withColumn("label", 
                when(col(colRate).geq(50.0), 1.0).otherwise(0.0))
                .filter(col(colRate).isNotNull())
                .na().drop();

        //2.кодируем Entity (StringIndexer) и применяем One-Hot Encoding
        StringIndexer indexer = new StringIndexer()
                .setInputCol("Entity")
                .setOutputCol("entityIndex")
                .setHandleInvalid("keep");

        Dataset<Row> indexedDf = indexer.fit(preparedDf).transform(preparedDf);

        OneHotEncoder encoder = new OneHotEncoder()
                .setInputCol("entityIndex")
                .setOutputCol("entityVec");

        Dataset<Row> encodedDf = encoder.fit(indexedDf).transform(indexedDf);

        //3.нормализуем год (вычитаем 2000)
        Dataset<Row> finalDf = encodedDf.withColumn("yearNorm", col("Year").minus(2000.0));

        //4.собираем признаки в вектор
        VectorAssembler assembler = new VectorAssembler()
                .setInputCols(new String[]{"entityVec", "yearNorm"})
                .setOutputCol("features");

        Dataset<Row> mlData = assembler.transform(finalDf)
                .select("features", "label", "Entity", "Year");

        //5.разделяем данные на train (70%) и test (30%)
        Dataset<Row>[] splits = mlData.randomSplit(new double[]{0.7, 0.3}, 1234L);
        Dataset<Row> trainData = splits[0];
        Dataset<Row> testData = splits[1];

        System.out.println("Размер обучающей выборки: " + trainData.count());
        System.out.println("Размер тестовой выборки: " + testData.count());

        //6.обучаем логистическую регрессию
        System.out.println("\n--- ОБУЧЕНИЕ МОДЕЛИ ЛОГИСТИЧЕСКОЙ РЕГРЕССИИ ---");
        LogisticRegression lr = new LogisticRegression()
                .setMaxIter(100)
                .setRegParam(0.01);

        LogisticRegressionModel model = lr.fit(trainData);
        
        System.out.println("Модель успешно обучена.");
        System.out.printf("Точка пересечения (Intercept): %.4f\n", model.intercept());
        System.out.println("Количество признаков (коэффициентов): " + model.coefficients().size());
        System.out.println("Первые 5 коэффициентов модели: " + 
                java.util.Arrays.toString(java.util.Arrays.copyOf(model.coefficients().toArray(), 5)));

        //7.предсказания
        Dataset<Row> predictions = model.transform(testData);

        //8.метрики
        MulticlassClassificationEvaluator evaluator = new MulticlassClassificationEvaluator()
                .setLabelCol("label")
                .setPredictionCol("prediction")
                .setMetricName("accuracy");

        double accuracy = evaluator.evaluate(predictions);
        
        BinaryClassificationEvaluator binaryEvaluator = new BinaryClassificationEvaluator()
                .setLabelCol("label")
                .setRawPredictionCol("rawPrediction")
                .setMetricName("areaUnderROC");
        double auc = binaryEvaluator.evaluate(predictions);

        Dataset<Tuple2<Double, Double>> predictionAndLabels = predictions
                .select("prediction", "label")
                .map((MapFunction<Row, Tuple2<Double, Double>>) row -> 
                        new Tuple2<>(row.getDouble(0), row.getDouble(1)), 
                     Encoders.tuple(Encoders.DOUBLE(), Encoders.DOUBLE()));

        MulticlassMetrics metrics = new MulticlassMetrics(predictionAndLabels.toJavaRDD().rdd());
        System.out.println("\n--- МАТРИЦА ОШИБОК (Confusion Matrix) ---");
        System.out.println(metrics.confusionMatrix().toString());

        //9.вывод результатов
        System.out.println("\n=================================================");
        System.out.println(" РЕЗУЛЬТАТЫ ОЦЕНКИ МОДЕЛИ");
        System.out.println("=================================================");
        System.out.printf("Точность (Accuracy) на тесте: %.2f%%\n", accuracy * 100);
        System.out.printf("Площадь под ROC-кривой (AUC): %.4f\n", auc);
        System.out.println("=================================================");

        System.out.println("\n--- ПРИМЕРЫ ПРЕДСКАЗАНИЙ (ТОП-10 СТРОК) ---");
        predictions.select("Entity", "Year", "label", "prediction")
                .show(10, false);
    }
}