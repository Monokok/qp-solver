package ru.qpsolver

import com.joptimizer.functions.ConvexMultivariateRealFunction
import com.joptimizer.functions.LinearMultivariateRealFunction
import com.joptimizer.functions.PSDQuadraticMultivariateRealFunction
import com.joptimizer.optimizers.JOptimizer
import com.joptimizer.optimizers.OptimizationRequest
import kotlin.math.abs

class BalanceService {

    /**
     * Основная точка входа сервиса: принимает человекочитаемую схему из потоков,
     * узлов и дополнительных связей, а внутри превращает ее в задачу оптимизации.
     */
    fun calculate(request: BalanceCalculationRequest): BalanceCalculationResponse {
        validate(request)               //Валидация входных данных

        val flowIndex = request.flows.mapIndexed { index, flow -> flow.id to index }.toMap()    //Это отображение (map) для быстрого поиска индекса потока по его ID. Нужно, чтобы при построении уравнений баланса (узлы, связи) эффективно находить, в какую колонку матрицы ставить коэффициент для конкретного потока.
        val equalities = buildEqualities(request, flowIndex)    //Построение системы равенств
        val qpResult = solve(request.flows, equalities)         //Формирование целевой функции и применение её к объекту JOptimizer solver

        if (qpResult == null) {
            return BalanceCalculationResponse(
                status = BalanceStatus.NOT_BALANCED,
                message = "Balance was not found within the specified technology constraints.",
            )
        }

        return BalanceCalculationResponse(
            status = BalanceStatus.BALANCED,
            message = "Balance was found within the specified accuracy.",
            flows = buildFlowOutputs(request.flows, qpResult),
            nodes = buildNodeOutputs(request, flowIndex, qpResult),
            relations = buildRelationOutputs(request, flowIndex, qpResult),
        )
    }

    /**
     * Валидация входных данных
     * Проверка на уникальность id, диапазоны, наличие значений для измеряемых потоков.
     */
    private fun validate(request: BalanceCalculationRequest) {
        require(request.flows.isNotEmpty()) { "At least one flow is required." }
        require(request.nodes.isNotEmpty()) { "At least one balance node is required." }

        val flowIds = mutableSetOf<String>()
        request.flows.forEach { flow ->
            require(flow.id.isNotBlank()) { "Flow id must not be blank." }
            require(flowIds.add(flow.id)) { "Flow id '${flow.id}' is duplicated." }
            require(flow.technology.min <= flow.technology.max) {
                "Technology min must be less than or equal to max for flow '${flow.id}'."
            }
            if (flow.measured) {
                // Измеряемый поток должен иметь исходное значение и метрологическую погрешность.
                require(flow.value != null) { "Measured flow '${flow.id}' must have value." }
                require(flow.tolerance != null && flow.tolerance >= 0.0) {
                    "Measured flow '${flow.id}' must have non-negative tolerance."
                }
            }
        }

        request.nodes.forEach { node ->
            require(node.id.isNotBlank()) { "Node id must not be blank." }
        }

        request.relations.forEach { relation ->
            require(relation.id.isNotBlank()) { "Relation id must not be blank." }
            require(relation.terms.isNotEmpty()) { "Relation '${relation.id}' must contain at least one term." }
            relation.terms.forEach { term ->
                require(term.flowId in flowIds) {
                    "Relation '${relation.id}' references unknown flow '${term.flowId}'."
                }
            }
        }
    }

    /**
     * Построение системы равенств
     * Для каждого узла: сумма входящих – сумма исходящих = ожидаемый баланс (коэффициенты +1/−1).
     * Каждая пользовательская связь: ∑ коэф_i * flow_i = const.
     */
    private fun buildEqualities(
        request: BalanceCalculationRequest,
        flowIndex: Map<String, Int>,
    ): List<LinearEquality> {
        val result = mutableListOf<LinearEquality>()
        val n = request.flows.size

        // Баланс узла: входящие потоки идут с коэффициентом +1, исходящие с -1.
        // Так из связей from/to получается привычное равенство A * x = b.
        request.nodes.forEach { node ->
            val row = DoubleArray(n)
            request.flows.forEachIndexed { index, flow ->
                if (flow.to == node.id) row[index] += 1.0
                if (flow.from == node.id) row[index] -= 1.0
            }
            result.add(LinearEquality(row, node.expectedBalance))
        }

        // Дополнительные пользовательские связи вида x1 - 10*x2 = 0.
        request.relations.forEach { relation ->
            val row = DoubleArray(n)
            relation.terms.forEach { term ->
                row[flowIndex.getValue(term.flowId)] += term.coefficient
            }
            result.add(LinearEquality(row, relation.equals))
        }

        return result
    }

    /**
     * Решает задачу квадратичного программирования через JOptimizer.
     *
     * Внутри формируется задача:
     *
     * min sum((x_i - value_i)^2 / tolerance_i^2)
     *
     * В сумму входят только измеряемые потоки. Неизмеряемые потоки остаются
     * переменными задачи, участвуют в балансах и технологических ограничениях,
     * но не притягиваются к какому-либо измеренному значению.
     *
     * Ограничения:
     * - равенства [equalities]: балансы узлов и дополнительные связи;
     * - технологические границы: technology.min <= x_i <= technology.max.
     *
     * tolerance/sigma не задает жесткий коридор. Он используется как вес:
     * чем меньше tolerance, тем сильнее solver штрафует отклонение от value.
     *
     * @param flows потоки, которые являются переменными задачи
     * @param equalities линейные равенства вида A * x = b
     * @return массив сбалансированных значений потоков или null, если решение не найдено
     */
    private fun solve(
        flows: List<FlowInput>,
        equalities: List<LinearEquality>,
    ): DoubleArray? {
        val n = flows.size
        val h = Array(n) { DoubleArray(n) }
        val f = DoubleArray(n)

        // Целевая функция:
        // sum((x_i - value_i)^2 / tolerance_i^2) только для измеряемых потоков.
        flows.forEachIndexed { index, flow ->
            if (flow.measured) {
                val tolerance = flow.tolerance!!
                val weight = if (tolerance == 0.0) 1.0e12 else 1.0 / (tolerance * tolerance)
                h[index][index] = 2.0 * weight
                f[index] = -2.0 * flow.value!! * weight
            } else {
                // Неизмеряемый поток не должен тянуться к какому-либо измерению.
                // Малый вес нужен только для численной устойчивости PSD-матрицы.
                h[index][index] = NUMERICAL_REGULARIZATION
            }
        }

        val inequalities = mutableListOf<ConvexMultivariateRealFunction>()
        flows.forEachIndexed { index, flow ->
            // Технологические ограничения: физический диапазон работы потока.
            addLowerBound(inequalities, n, index, flow.technology.min)
            addUpperBound(inequalities, n, index, flow.technology.max)
        }

        val request = OptimizationRequest().apply {
            // PSD (положительно полуопределённая) используется вместо PD
            // (строго положительно определённая), т.к. неизмеряемые потоки не участвуют
            // в основной целевой функции и матрица может быть только полуопределенной.
            setF0(PSDQuadraticMultivariateRealFunction(h, f, 0.0))
            setA(equalities.map { it.coefficients }.toTypedArray())
            setB(equalities.map { it.value }.toDoubleArray())
            setFi(inequalities.toTypedArray())
            setTolerance(1e-7)
            setToleranceFeas(1e-7)
            setCheckKKTSolutionAccuracy(true)
        }

        return try {
            JOptimizer().apply { setOptimizationRequest(request) }.let { optimizer ->
                optimizer.optimize()
                optimizer.optimizationResponse.solution
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Добавляет нижнюю границу x_i >= lowerBound.
     *
     * JOptimizer принимает неравенства только в форме f(x) <= 0,
     * поэтому нижняя граница преобразуется в -x_i + lowerBound <= 0.
     *
     * @param inequalities список ограничений, в который добавляется новое неравенство
     * @param variablesCount количество потоков-переменных
     * @param index индекс потока x_i
     * @param lowerBound нижняя граница потока
     */
    private fun addLowerBound(
        inequalities: MutableList<ConvexMultivariateRealFunction>,
        variablesCount: Int,
        index: Int,
        lowerBound: Double,
    ) {
        val coefficients = DoubleArray(variablesCount)
        coefficients[index] = -1.0
        inequalities.add(LinearMultivariateRealFunction(coefficients, lowerBound))
    }

    /**
     * Добавляет верхнюю границу x_i <= upperBound.
     *
     * JOptimizer принимает неравенства только в форме f(x) <= 0,
     * поэтому верхняя граница записывается как x_i - upperBound <= 0.
     *
     * @param inequalities список ограничений, в который добавляется новое неравенство
     * @param variablesCount количество потоков-переменных
     * @param index индекс потока x_i
     * @param upperBound верхняя граница потока
     */
    private fun addUpperBound(
        inequalities: MutableList<ConvexMultivariateRealFunction>,
        variablesCount: Int,
        index: Int,
        upperBound: Double,
    ) {
        val coefficients = DoubleArray(variablesCount)
        coefficients[index] = 1.0
        inequalities.add(LinearMultivariateRealFunction(coefficients, -upperBound))
    }

    /**
     * Создание выходных данных для клиента
     */
    private fun buildFlowOutputs(flows: List<FlowInput>, solution: DoubleArray): List<BalancedFlowOutput> =
        flows.mapIndexed { index, flow ->
            val balancedValue = solution[index]
            val correction = flow.value?.let { balancedValue - it }
            // В ответе возвращаем не только число, но и понятные проверки ограничений.
            BalancedFlowOutput(
                id = flow.id,
                name = flow.name,
                measured = flow.measured,
                initialValue = flow.value,
                balancedValue = balancedValue,
                correction = correction,
                withinMetrology = if (flow.measured) {
                    val value = flow.value!!
                    val tolerance = flow.tolerance!!
                    balancedValue >= value - tolerance - CHECK_TOLERANCE &&
                        balancedValue <= value + tolerance + CHECK_TOLERANCE
                } else {
                    null
                },
                withinTechnology = balancedValue >= flow.technology.min - CHECK_TOLERANCE &&
                    balancedValue <= flow.technology.max + CHECK_TOLERANCE,
            )
        }

    private fun buildNodeOutputs(
        request: BalanceCalculationRequest,
        flowIndex: Map<String, Int>,
        solution: DoubleArray,
    ): List<NodeBalanceOutput> =
        request.nodes.map { node ->
            var actual = 0.0
            request.flows.forEach { flow ->
                val value = solution[flowIndex.getValue(flow.id)]
                if (flow.to == node.id) actual += value
                if (flow.from == node.id) actual -= value
            }
            val residual = abs(actual - node.expectedBalance)
            NodeBalanceOutput(
                id = node.id,
                expectedBalance = node.expectedBalance,
                actualBalance = actual,
                residual = residual,
                balanced = residual <= CHECK_TOLERANCE,
            )
        }

    private fun buildRelationOutputs(
        request: BalanceCalculationRequest,
        flowIndex: Map<String, Int>,
        solution: DoubleArray,
    ): List<RelationCheckOutput> =
        request.relations.map { relation ->
            val actual = relation.terms.sumOf { term ->
                term.coefficient * solution[flowIndex.getValue(term.flowId)]
            }
            val residual = abs(actual - relation.equals)
            RelationCheckOutput(
                id = relation.id,
                expected = relation.equals,
                actual = actual,
                residual = residual,
                satisfied = residual <= CHECK_TOLERANCE,
            )
        }

    private data class LinearEquality(
        val coefficients: DoubleArray,
        val value: Double,
    )

    private companion object {
        const val CHECK_TOLERANCE = 1e-6
        const val NUMERICAL_REGULARIZATION = 1e-6
    }
}
