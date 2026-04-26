package ru.qpsolver

import kotlinx.serialization.Serializable

/**
 * Модель входного запроса на расчет баланса.
 *
 * @param flows список потоков системы
 * @param nodes список узлов, в которых должен выполняться баланс
 * @param relations дополнительные линейные связи между потоками, например x1 = 10 * x2
 */
@Serializable
data class BalanceCalculationRequest(
    val flows: List<FlowInput>,
    val nodes: List<NodeInput>,
    val relations: List<FlowRelationInput> = emptyList(),
)

/**
 * Модель входного потока.
 *
 * Поток участвует в балансе через поля [from] и [to]. Если поток измеряемый,
 * он также участвует в целевой функции оптимизации. [tolerance] используется
 * как вес доверия к измерению: чем меньше погрешность, тем дороже отклонение
 * от [value].
 *
 * @param id уникальный идентификатор потока
 * @param name человекочитаемое название потока
 * @param from идентификатор узла, из которого поток выходит; null означает внешний источник/границу
 * @param to идентификатор узла, в который поток входит; null означает внешний приемник/границу
 * @param measured признак измеряемости; неизмеряемый поток не входит в целевую функцию
 * @param value измеренное значение потока; обязательно только для измеряемых потоков
 * @param tolerance метрологическая погрешность измерения; используется только для измеряемых потоков
 * @param technology технологические ограничения на допустимые значения потока
 */
@Serializable
data class FlowInput(
    val id: String,
    val name: String? = null,
    val from: String? = null,
    val to: String? = null,
    val measured: Boolean = true,
    val value: Double? = null,
    val tolerance: Double? = null,
    val technology: FlowRangeInput = FlowRangeInput(),
)

/**
 * Технологический диапазон допустимых значений потока.
 *
 * @param min нижняя технологическая граница, обычно 0
 * @param max верхняя технологическая граница, например вместимость/пропускная способность
 */
@Serializable
data class FlowRangeInput(
    val min: Double = 0.0,
    val max: Double = 10000.0,
)

/**
 * Узел системы, для которого строится уравнение баланса.
 *
 * @param id уникальный идентификатор узла
 * @param expectedBalance правая часть балансового уравнения; обычно 0
 */
@Serializable
data class NodeInput(
    val id: String,
    val expectedBalance: Double = 0.0,
)

/**
 * Дополнительная линейная связь между потоками.
 *
 * Пример: x1 = 10 * x2 задается как terms = [1*x1, -10*x2], equals = 0.
 *
 * @param id уникальный идентификатор связи
 * @param description пояснение для пользователя
 * @param terms слагаемые левой части уравнения
 * @param equals правая часть уравнения
 */
@Serializable
data class FlowRelationInput(
    val id: String,
    val description: String? = null,
    val terms: List<FlowRelationTermInput>,
    val equals: Double = 0.0,
)

/**
 * Одно слагаемое линейной связи.
 *
 * @param flowId идентификатор потока
 * @param coefficient коэффициент при этом потоке
 */
@Serializable
data class FlowRelationTermInput(
    val flowId: String,
    val coefficient: Double,
)

/**
 * Результат расчета баланса.
 *
 * @param status общий статус расчета
 * @param message человекочитаемое описание результата
 * @param flows рассчитанные значения потоков
 * @param nodes проверка баланса по узлам
 * @param relations проверка дополнительных связей
 */
@Serializable
data class BalanceCalculationResponse(
    val status: BalanceStatus,
    val message: String,
    val flows: List<BalancedFlowOutput> = emptyList(),
    val nodes: List<NodeBalanceOutput> = emptyList(),
    val relations: List<RelationCheckOutput> = emptyList(),
)

@Serializable
enum class BalanceStatus {
    BALANCED,
    NOT_BALANCED,
}

/**
 * Результат расчета одного потока.
 *
 * @param id идентификатор потока
 * @param name человекочитаемое название потока
 * @param measured признак измеряемости из запроса
 * @param initialValue исходное значение, если оно было задано
 * @param balancedValue рассчитанное сбалансированное значение
 * @param correction поправка относительно исходного значения
 * @param withinMetrology информационная проверка попадания в value +/- tolerance; null для неизмеряемых потоков
 * @param withinTechnology результат проверки технологических ограничений
 */
@Serializable
data class BalancedFlowOutput(
    val id: String,
    val name: String? = null,
    val measured: Boolean,
    val initialValue: Double? = null,
    val balancedValue: Double,
    val correction: Double? = null,
    val withinMetrology: Boolean? = null,
    val withinTechnology: Boolean,
)

/**
 * Результат проверки баланса одного узла.
 *
 * @param id идентификатор узла
 * @param expectedBalance ожидаемая правая часть баланса
 * @param actualBalance фактически рассчитанная левая часть баланса
 * @param residual абсолютная невязка баланса
 * @param balanced выполняется ли баланс с заданной точностью
 */
@Serializable
data class NodeBalanceOutput(
    val id: String,
    val expectedBalance: Double,
    val actualBalance: Double,
    val residual: Double,
    val balanced: Boolean,
)

/**
 * Результат проверки дополнительной линейной связи.
 *
 * @param id идентификатор связи
 * @param expected ожидаемая правая часть уравнения
 * @param actual фактически рассчитанная левая часть уравнения
 * @param residual абсолютная невязка связи
 * @param satisfied выполняется ли связь с заданной точностью
 */
@Serializable
data class RelationCheckOutput(
    val id: String,
    val expected: Double,
    val actual: Double,
    val residual: Double,
    val satisfied: Boolean,
)
