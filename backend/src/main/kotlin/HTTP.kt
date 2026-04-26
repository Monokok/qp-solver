package ru.qpsolver

import io.ktor.http.*
import io.ktor.openapi.*
import io.ktor.server.application.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.plugins.openapi.*
import io.ktor.server.plugins.swagger.*
import io.ktor.server.routing.*
import io.ktor.server.routing.openapi.*

fun Application.configureHTTP() {
    install(CORS) {
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Patch)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader("MyCustomHeader")
        anyHost() // @TODO: Don't do this in production if possible. Try to limit it.
    }

    val openApiSource = OpenApiDocSource.Routing()
    routing {
        openAPI(path = "openapi") {
            info = OpenApiInfo(
                title = "QP Solver API",
                version = "1.0.0",
                description = "API for constrained flow balance calculation.",
            )
            source = openApiSource
        }
        swaggerUI(path = "swagger") {
            info = OpenApiInfo(
                title = "QP Solver API",
                version = "1.0.0",
                description = "API for constrained flow balance calculation.",
            )
            source = openApiSource
        }
    }
}
