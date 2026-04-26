package ru.qpsolver

import io.ktor.client.request.header
import io.ktor.client.request.get
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApplicationTest {

    @Test
    fun testHealthLive() = testApplication {
        application {
            module()
        }
        client.get("/api/health/live").apply {
            assertEquals(HttpStatusCode.OK, status)
            assertEquals("OK", bodyAsText())
        }
    }

    @Test
    fun testHealthReady() = testApplication {
        application {
            module()
        }
        client.get("/api/health/ready").apply {
            assertEquals(HttpStatusCode.OK, status)
            assertEquals("OK", bodyAsText())
        }
    }

    @Test
    fun testOpenApiContainsHealthAndBalanceEndpoints() = testApplication {
        application {
            module()
        }
        client.get("/openapi").apply {
            assertEquals(HttpStatusCode.OK, status)
            val body = bodyAsText()
            assertTrue(body.contains("/api/health/live"))
            assertTrue(body.contains("/api/health/ready"))
            assertTrue(body.contains("/api/balance/calculate"))
        }
    }

    @Test
    fun testCalculateBalance() = testApplication {
        application {
            module()
        }
        client.post("/api/balance/calculate") {
            contentType(ContentType.Application.Json)
            setBody(
                """
                {
                  "flows": [
                    { "id": "feed", "to": "unit", "measured": true, "value": 10.0, "tolerance": 1.5 },
                    { "id": "product", "from": "unit", "measured": true, "value": 8.0, "tolerance": 1.5 }
                  ],
                  "nodes": [
                    { "id": "unit" }
                  ]
                }
                """.trimIndent()
            )
        }.apply {
            assertEquals(HttpStatusCode.OK, status)
            val json = Json.parseToJsonElement(bodyAsText()).jsonObject
            assertEquals("BALANCED", json["status"]?.jsonPrimitive?.content)
            val flows = json["flows"]!!.jsonArray
            assertEquals(2, flows.size)
            val feed = flows.first { it.jsonObject["id"]?.jsonPrimitive?.content == "feed" }.jsonObject
            assertTrue(feed["balancedValue"]!!.jsonPrimitive.double > 8.9)
            assertTrue(feed["balancedValue"]!!.jsonPrimitive.double < 9.1)
        }
    }

    @Test
    fun testCorsPreflightForBalanceCalculation() = testApplication {
        application {
            module()
        }
        client.options("/api/balance/calculate") {
            header(HttpHeaders.Origin, "http://localhost:5173")
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type")
        }.apply {
            assertEquals(HttpStatusCode.OK, status)
            assertEquals("*", headers[HttpHeaders.AccessControlAllowOrigin])
            assertTrue(headers[HttpHeaders.AccessControlAllowHeaders]?.contains("Content-Type") == true)
        }
    }
}
