import com.joptimizer.functions.ConvexMultivariateRealFunction
import com.joptimizer.functions.LinearMultivariateRealFunction
import com.joptimizer.functions.PDQuadraticMultivariateRealFunction
import com.joptimizer.optimizers.JOptimizer
import com.joptimizer.optimizers.OptimizationRequest

fun main() {
    //исходное уравнение: 0.001x1² + 0.0001x2² − 4x1 − 2x2 → min
    //Библиотека JOptimizer ожидает квадратичную функцию в виде:
    //½ xᵀQx + cᵀx
    //Поэтому исходные коэффициенты преобразуются:
    //Исходный квадратичный член: 0.001x1² → в форме ½·Q это дает ½·0.002x1²
    //Исходный квадратичный член: 0.0001x2² → ½·0.0002x2²

    // Q - матрица квадратичных коэффициентов функции цели. (ВАЖНО: умножили на 2)
    val Q = arrayOf(
        doubleArrayOf(0.0002, 0.0),
        doubleArrayOf(0.0, 0.0002)
    )

    // c - коэффициенты при x1 и x2
    val c = doubleArrayOf(-7.0, -4.0)

    //класс в JOptimizer, который представляет выпуклую квадратичную функцию вида: ½ xᵀQx + cᵀx + d
    val objective = PDQuadraticMultivariateRealFunction(Q, c, 0.0)

    //объект, который содержит все параметры задачи оптимизации:
    val or = OptimizationRequest()
    or.f0 = objective   //целевая функция (обязательный параметр)

    //В JOptimizer линейные ограничения задаются в форме:
    //a·x + b ≤ 0
    val constraints = arrayOf(
        LinearMultivariateRealFunction(doubleArrayOf(3.0, 3.0), -200.0),  // древесина
        LinearMultivariateRealFunction(doubleArrayOf(7.0, 1.0), -380.0),   // сталь
        LinearMultivariateRealFunction(doubleArrayOf(-1.0, 0.0), 0.0),      // x1 ≥ 0
        LinearMultivariateRealFunction(doubleArrayOf(0.0, -1.0), 0.0)       // x2 ≥ 0
    )

    or.fi = constraints //массив функций ограничений

    val opt = JOptimizer()
    opt.setOptimizationRequest(or)  // устанавливаем задачу
    opt.optimize()      // решаем

    val sol = opt.optimizationResponse.solution  // получаем решение

    println("x1 (tables): ${sol[0]}")
    println("x2 (chairs): ${sol[1]}")
    println()
    println("Bounds check:")
    println("wood: 3*${sol[0]} + 3*${sol[1]} = ${3*sol[0] + 3*sol[1]} <= 200")
    println("steel: 7*${sol[0]} + 1*${sol[1]} = ${7*sol[0] + sol[1]} <= 380")
}