import com.joptimizer.functions.ConvexMultivariateRealFunction
import com.joptimizer.functions.LinearMultivariateRealFunction
import com.joptimizer.functions.PDQuadraticMultivariateRealFunction
import com.joptimizer.optimizers.JOptimizer
import com.joptimizer.optimizers.OptimizationRequest

fun main() {
    System.setOut(java.io.PrintStream(System.out, true, "UTF-8"))
    System.setProperty("log4j.defaultInitOverride", "true") //убрали логи от log4j
//    println("Оригинальная схема")
//    test1Original()
//
//    println("\nВариант 7")
//    test2V1()

    println("\nВариант 7 + условие")
    test3V1Modified()
}

fun test1Original() {
    /**
     * Значения потоков (Flows) из Excel
     */
    val x0 = doubleArrayOf(10.005, 3.033, 6.831, 1.985, 5.093, 4.057, 0.991)

    /**
     * Грубый допуск/погрешность - Tolerance Crude
     */
    val sigma = doubleArrayOf(0.200, 0.121, 0.683, 0.040, 0.102, 0.081, 0.020)

    /**
     * Значения потоков (Flows) из Excel
     */
    val Aeq = arrayOf(
        doubleArrayOf(1.0, -1.0, -1.0, 0.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 1.0, -1.0, -1.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.0, -1.0, -1.0)
    )

    /**
     * Правая часть системы линейных уравнений:
     * A * x=b
     * Aeq * x = beq
     */
    val beq = doubleArrayOf(0.0, 0.0, 0.0)

    solveQP(x0, sigma, Aeq, beq)
}

fun test2V1() {

    /**
     * Значения потоков (Flows) из Excel
     */
    val x0 = doubleArrayOf(10.005, 3.033, 6.831, 1.985, 5.093, 4.057, 0.991, 6.666)

    /**
     * Грубый допуск/погрешность - Tolerance Crude
     */
    val sigma = doubleArrayOf(0.200, 0.121, 0.683, 0.040, 0.102, 0.081, 0.020, 0.667)

    /**
     * Значения потоков (Flows) из Excel
     */
    val Aeq = arrayOf(
        doubleArrayOf(1.0, -1.0, -1.0, 0.0, 0.0, 0.0, 0.0, -1.0),
        doubleArrayOf(0.0, 0.0, 1.0, -1.0, -1.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.0, -1.0, -1.0, 0.0)
    )

    /**
     * Правая часть системы линейных уравнений:
     * A * x=b
     * Aeq * x = beq
     */
    val beq = doubleArrayOf(0.0, 0.0, 0.0)  // 0 - "в каждом узле система замкнута, ничего не теряется и не появляется"

    solveQP(x0, sigma, Aeq, beq)
}

fun test3V1Modified() {
    /**
     * Значения потоков (Flows) из Excel
     */
    val x0 = doubleArrayOf(10.005, 3.033, 6.831, 1.985, 5.093, 4.057, 0.991, 6.666)

    /**
     * Грубый допуск/погрешность - Tolerance Crude
     */
    val sigma = doubleArrayOf(0.200, 0.121, 0.683, 0.040, 0.102, 0.081, 0.020, 0.667)

    /**
     * Матрица связей
     * значение перового потока было в 10 раз больше сбалансированное значения второго.
     */
    val Aeq = arrayOf(
        //3 балансовых уравнения (узлов)
        doubleArrayOf(1.0, -1.0, -1.0, 0.0, 0.0, 0.0, 0.0, -1.0),
        doubleArrayOf(0.0, 0.0, 1.0, -1.0, -1.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.0, -1.0, -1.0, 0.0),
        //доп условие - первый поток в 10 раз больше второго
        //x1 = 10x2 => x1 - 10x2 = 0 --> 1.0 и -10.0
        doubleArrayOf(1.0, -10.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
    )

    /**
     * Правая часть системы линейных уравнений:
     * A * x=b
     * Aeq * x = beq
     */
    val beq =
        doubleArrayOf(0.0, 0.0, 0.0, 0.0)  // 0 - "в каждом узле система замкнута, ничего не теряется и не появляется"

    solveQP(x0, sigma, Aeq, beq)
}


/**
 * Решение задачи квадратичного программирования
 *
 * Минимизируется отклонение потоков от измеренных значений
 * с учётом их погрешностей при соблюдении балансов:
 *
 *   min Σ((xi - x0i)^2 / σi^2),  при  A * x = b
 *
 * [x0] исходные измеренные потоки
 * [sigma] погрешности измерений (доверие к каждому потоку)
 * [Aeq] матрица связей/балансов (структура сети)
 * [beq] правая часть (если 0 -> то закон сохранения)
 */
fun solveQP(
    x0: DoubleArray,
    sigma: DoubleArray,
    Aeq: Array<DoubleArray>,
    beq: DoubleArray
) {
    // количество потоков (переменных задачи)
    val n = x0.size

    // === 1. Формируем квадратичную целевую функцию ===
    // Минимизируем: sum((xi - x0i)^2 / sigma_i^2)
    // Приводим к виду: (1/2)x^T H x + f^T x
    val H = Array(n) { DoubleArray(n) }     // матрица квадратичных коэффициентов
    val f = DoubleArray(n)                         // линейная часть


    for (i in 0 until n) {
        val weight = 1.0 / (sigma[i] * sigma[i])         // вес = 1 / дисперсия
        // Чем меньше sigma - тем больше штраф за изменение значения
        H[i][i] = 2.0 * weight
        // линейная часть (из раскрытия (x - x0) ** 2)
        f[i] = -2.0 * x0[i] * weight
    }
    // Создаём квадратичную функцию (всегда выпуклая - хорошо решается)
    val objective = PDQuadraticMultivariateRealFunction(H, f, 0.0)

    // === 2. Равенства (баланс потоков) ===
    // A * x = b
    // Обычно это закон сохранения: вход = выход
    val A = Aeq
    val b = beq

    // === 3. Неравенства (ограничения на потоки) ===
    // JOptimizer принимает ограничения только в виде: f(x) <= 0
    val inequalities = mutableListOf<ConvexMultivariateRealFunction>()

    for (i in 0 until n) {
        // --- Нижняя граница ---
        // x_i >= 0  →  -x_i <= 0
        // физический смысл: поток не может быть отрицательным
        val coeffMin = DoubleArray(n)
        coeffMin[i] = -1.0
        inequalities.add(LinearMultivariateRealFunction(coeffMin, 0.0))

        // --- Верхняя граница ---
        // x_i <= 10000 → x_i - 10000 <= 0
        // просто ограничение "сверху" (аналог бесконечности)
        val coeffMax = DoubleArray(n)
        coeffMax[i] = 1.0
        inequalities.add(LinearMultivariateRealFunction(coeffMax, -10000.0))
    }

    // === 4. Настройка задачи оптимизации ===
    val or = OptimizationRequest().apply {
        setF0(objective)    // целевая функция
        setA(A)             // матрица равенств
        setB(b)             // правая часть
        setFi(inequalities.toTypedArray())  // список неравенств

        // точность решения
        setTolerance(1e-6)              // точность оптимизации
        setToleranceFeas(1e-6)          // точность выполнения ограничений

        // проверка условий оптимальности (KKT)
        setCheckKKTSolutionAccuracy(true)
    }

    // === 5. Создали экземпляр решателя и передали запрос ===
    val optimizer = JOptimizer()
    optimizer.setOptimizationRequest(or)

    try {
        //вызов просчета
        optimizer.optimize()

        //получаем результат
        val sol = optimizer.optimizationResponse.solution
        println("Сбалансированные потоки:")

        // вывод: сравнение "было / стало"
        for (i in sol.indices) {
            println("Поток ${i + 1}: %.4f (было %.4f)".format(sol[i], x0[i]))
        }

        println("\n--- Проверка выполнения балансовых уравнений ---")
        // Проверяем каждое балансовое уравнение
        // Проходим по всем строкам матрицы Aeq (каждая строка = одно уравнение баланса)
        for (rowIndex in Aeq.indices) {

            // Сумма для левой части уравнения: Σ(A[i][j] * x[j])
            var sum: Double = 0.0

            // Проходим по всем столбцам текущей строки (каждый столбец=переменная потока)
            // Умножаем коэффициент уравнения на соответствующее значение потока
            for (colIndex in Aeq[rowIndex].indices) {
                sum += Aeq[rowIndex][colIndex] * sol[colIndex]
            }

            // Проверка, насколько sum близко к правой части (beq[rowIndex])
            // Получаем правую часть (обычно 0 для балансов)
            val rightSide = if (rowIndex < beq.size) beq[rowIndex] else 0.0

            // Вычисляем невязку
            val residual = Math.abs(sum - rightSide)

            println("  Уравнение ${rowIndex + 1}:")
//            println("  Левая часть: ${sum}")
            println("  Левая часть:  %.12e".format(sum))

            println("  Правая часть: ${rightSide}")
//            println("  Невязка: %.6e".format(residual))

            // Проверяем, выполняется ли с заданной точностью
            if (residual < 1e-6) {
                println("  Баланс выполняется с заданной точностью: ${1e-6}")
            } else {
                println("  Баланс НЕ выполняется!")
            }

            // Для наглядности показываем само уравнение
            print("  Уравнение: ")
            for (colIndex in Aeq[rowIndex].indices) {
                val coeff = Aeq[rowIndex][colIndex]
                if (coeff != 0.0) {
                    if (coeff > 0 && colIndex > 0) print(" + ")
                    if (coeff < 0) print(" - ")
                    val absCoeff = if (coeff < 0) -coeff else coeff
                    if (absCoeff != 1.0) print("${absCoeff}·")
                    print("x${colIndex + 1}")
                }
            }
            println(" = ${rightSide}")

            // подставляем чисел
            var firstTerm = true
            for (colIndex in Aeq[rowIndex].indices) {
                val coeff = Aeq[rowIndex][colIndex]
                if (coeff != 0.0) {
                    val value = sol[colIndex]
                    val term = coeff * value

                    // Форматируем знак
                    if (term >= 0) {
                        if (!firstTerm) print(" + ")
                    } else {
                        print(" - ")
                    }

                    // Выводим абсолютное значение слагаемого
                    print(String.format("%.4f", Math.abs(term)))
                    firstTerm = false
                }
            }
            println(" = ${String.format("%.4f", sum)}")
        }

    } catch (e: Exception) {
        // если решение не найдено или численные проблемы
        println("Ошибка: ${e.message}")
    }
}