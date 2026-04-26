package ru.qpsolver

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BalanceServiceTest {

    private val service = BalanceService()

    @Test
    fun balancesOriginalSevenFlowScheme() {
        // Базовый пример из лабораторной: 7 измеряемых потоков и 3 балансовых узла.
        val response = service.calculate(originalSevenFlowRequest())

        assertEquals(BalanceStatus.BALANCED, response.status)
        response.nodes.forEach { node ->
            assertTrue(node.balanced, "Node ${node.id} must be balanced.")
            assertClose(0.0, node.residual, 1e-6)
        }
        response.flows.forEach { flow ->
            assertEquals(true, flow.withinTechnology)
            assertEquals(true, flow.withinMetrology)
        }
    }

    @Test
    fun balancesAdditionalMeasuredFlowUsingToleranceAsWeight() {
        // Вариант с x8 балансируется, потому что tolerance/sigma является весом,
        // а не жесткой метрологической границей.
        val response = service.calculate(
            originalSevenFlowRequest().copy(
                flows = originalSevenFlowRequest().flows + FlowInput(
                    id = "x8",
                    name = "Flow 8",
                    from = "node1",
                    to = null,
                    measured = true,
                    value = 6.666,
                    tolerance = 0.667,
                )
            )
        )

        assertEquals(BalanceStatus.BALANCED, response.status)
        response.nodes.forEach { assertClose(0.0, it.residual, 1e-6) }
    }

    @Test
    fun unmeasuredFlowDoesNotRequireMeasurementButParticipatesInBalance() {
        // Неизмеряемый поток не имеет value/tolerance и не входит в целевую функцию,
        // но должен вычисляться из баланса узла и технологических ограничений.
        val response = service.calculate(
            BalanceCalculationRequest(
                flows = listOf(
                    FlowInput(id = "feed", from = null, to = "unit", measured = true, value = 10.0, tolerance = 0.5),
                    FlowInput(id = "product", from = "unit", to = null, measured = false),
                ),
                nodes = listOf(NodeInput(id = "unit")),
            )
        )

        assertEquals(BalanceStatus.BALANCED, response.status)
        val product = response.flows.single { it.id == "product" }
        assertNull(product.withinMetrology)
        assertClose(10.0, product.balancedValue, 1e-5)
    }

    @Test
    fun balancesMeasuredFlowsEvenWhenOneSigmaRangesDoNotIntersect() {
        // Непересекающиеся value +/- tolerance больше не делают задачу невозможной:
        // sigma влияет на штраф отклонения, но не задает жесткую границу.
        val response = service.calculate(
            BalanceCalculationRequest(
                flows = listOf(
                    FlowInput(id = "feed", from = null, to = "unit", measured = true, value = 10.0, tolerance = 0.1),
                    FlowInput(id = "product", from = "unit", to = null, measured = true, value = 8.0, tolerance = 0.1),
                ),
                nodes = listOf(NodeInput(id = "unit")),
            )
        )

        assertEquals(BalanceStatus.BALANCED, response.status)
        assertClose(0.0, response.nodes.single().residual, 1e-6)
    }

    @Test
    fun additionalRelationIsCheckedWhenFeasible() {
        // Дополнительная связь задается не матрицей, а понятным списком членов:
        // feed - 10 * side = 0.
        val response = service.calculate(
            BalanceCalculationRequest(
                flows = listOf(
                    FlowInput(id = "feed", from = null, to = "unit", measured = true, value = 10.0, tolerance = 1.0),
                    FlowInput(id = "side", from = "unit", to = null, measured = false),
                    FlowInput(id = "product", from = "unit", to = null, measured = true, value = 9.0, tolerance = 0.5),
                ),
                nodes = listOf(NodeInput(id = "unit")),
                relations = listOf(
                    FlowRelationInput(
                        id = "feed-is-ten-side",
                        terms = listOf(
                            FlowRelationTermInput(flowId = "feed", coefficient = 1.0),
                            FlowRelationTermInput(flowId = "side", coefficient = -10.0),
                        ),
                    )
                ),
            )
        )

        assertEquals(BalanceStatus.BALANCED, response.status)
        assertNotNull(response.relations.singleOrNull { it.id == "feed-is-ten-side" })
        assertTrue(response.relations.single().satisfied)
        assertClose(0.0, response.relations.single().residual, 1e-6)
    }

    @Test
    fun laboratoryRelationX1EqualsTenX2BalancesWithSoftSigmaWeights() {
        // Лабораторное условие x1 = 10*x2 теперь может быть выполнено,
        // потому что sigma используется как вес в целевой функции.
        val response = service.calculate(
            originalSevenFlowRequest().copy(
                flows = originalSevenFlowRequest().flows + FlowInput(
                    id = "x8",
                    name = "Flow 8",
                    from = "node1",
                    to = null,
                    measured = true,
                    value = 6.666,
                    tolerance = 0.667,
                ),
                relations = listOf(
                    FlowRelationInput(
                        id = "x1-equals-10-x2",
                        terms = listOf(
                            FlowRelationTermInput(flowId = "x1", coefficient = 1.0),
                            FlowRelationTermInput(flowId = "x2", coefficient = -10.0),
                        ),
                    )
                ),
            )
        )

        assertEquals(BalanceStatus.BALANCED, response.status)
        assertTrue(response.relations.single().satisfied)
        assertClose(0.0, response.relations.single().residual, 1e-6)
    }

    private fun originalSevenFlowRequest() = BalanceCalculationRequest(
        // Схема строится через from/to. Матрица баланса появляется только внутри сервиса.
        flows = listOf(
            FlowInput(id = "x1", name = "Flow 1", from = null, to = "node1", value = 10.005, tolerance = 0.200),
            FlowInput(id = "x2", name = "Flow 2", from = "node1", to = null, value = 3.033, tolerance = 0.121),
            FlowInput(id = "x3", name = "Flow 3", from = "node1", to = "node2", value = 6.831, tolerance = 0.683),
            FlowInput(id = "x4", name = "Flow 4", from = "node2", to = null, value = 1.985, tolerance = 0.040),
            FlowInput(id = "x5", name = "Flow 5", from = "node2", to = "node3", value = 5.093, tolerance = 0.102),
            FlowInput(id = "x6", name = "Flow 6", from = "node3", to = null, value = 4.057, tolerance = 0.081),
            FlowInput(id = "x7", name = "Flow 7", from = "node3", to = null, value = 0.991, tolerance = 0.020),
        ),
        nodes = listOf(
            NodeInput(id = "node1"),
            NodeInput(id = "node2"),
            NodeInput(id = "node3"),
        )
    )

    private fun assertClose(expected: Double, actual: Double, tolerance: Double) {
        assertTrue(abs(expected - actual) <= tolerance, "Expected $actual to be within $tolerance of $expected")
    }
}
