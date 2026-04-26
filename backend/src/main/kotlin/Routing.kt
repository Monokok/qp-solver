package ru.qpsolver

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.openapi.*
import io.ktor.server.application.Application
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.routing.openapi.*
import kotlin.reflect.typeOf

fun Application.configureRouting() {
    val balanceService = BalanceService()

    routing {
        route("/api/health") {
            get("/live") {
                call.respondText("OK", ContentType.Text.Plain, HttpStatusCode.OK)
            }.describe {
                summary = "Liveness probe"
                description = "Returns OK when the application process is running."
                operationId = "getLiveness"
                tag("Health")
                responses {
                    response(HttpStatusCode.OK.value) {
                        description = "Application process is running."
                    }
                }
            }
            get("/ready") {
                call.respondText("OK", ContentType.Text.Plain, HttpStatusCode.OK)
            }.describe {
                summary = "Readiness probe"
                description = "Returns OK when the application is ready to receive traffic."
                operationId = "getReadiness"
                tag("Health")
                responses {
                    response(HttpStatusCode.OK.value) {
                        description = "Application is ready to receive traffic."
                    }
                }
            }
        }
        route("/api/balance") {
            post("/calculate") {
                try {
                    val request = call.receive<BalanceCalculationRequest>()
                    call.respond(HttpStatusCode.OK, balanceService.calculate(request))
                } catch (e: IllegalArgumentException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("status" to "BAD_REQUEST", "message" to (e.message ?: "Invalid request."))
                    )
                } catch (_: Exception) {
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        mapOf("status" to "ERROR", "message" to "Balance calculation failed.")
                    )
                }
            }.describe {
                summary = "Calculate flow balance"
                description = "Balances flows by nodes using technology and metrology constraints."
                operationId = "calculateBalance"
                tag("Balance")
                requestBody {
                    description = "Flow scheme with nodes, measured/unmeasured flows, and optional linear relations."
                    required = true
                    content {
                        schema = buildSchema(typeOf<BalanceCalculationRequest>())
                    }
                }
                responses {
                    response(HttpStatusCode.OK.value) {
                        description = "Balance calculation completed."
                        content {
                            schema = buildSchema(typeOf<BalanceCalculationResponse>())
                        }
                    }
                    response(HttpStatusCode.BadRequest.value) {
                        description = "Request contains invalid flow, node, or relation data."
                    }
                }
            }
        }
    }
}
