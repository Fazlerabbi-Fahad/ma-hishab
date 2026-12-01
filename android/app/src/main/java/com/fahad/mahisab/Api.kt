package com.fahad.mahisab

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Talks to the Express server (server.js). Call only from a background thread. */
class Api(baseUrl: String) {

    private val base = baseUrl.trim().trimEnd('/')

    fun list(): List<Entry> {
        val c = open("/api/entries", "GET")
        try {
            val arr = JSONArray(read(c))
            return (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        } finally {
            c.disconnect()
        }
    }

    fun add(date: String, name: String, amountText: String, amount: Double?): Entry {
        val body = JSONObject()
            .put("date", date)
            .put("name", name)
            .put("amountText", amountText)
            .put("amount", if (amount != null) amount else JSONObject.NULL)

        val c = open("/api/entries", "POST")
        try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return parse(JSONObject(read(c)))
        } finally {
            c.disconnect()
        }
    }

    fun delete(id: String) {
        val c = open("/api/entries/$id", "DELETE")
        try {
            read(c)
        } finally {
            c.disconnect()
        }
    }

    private fun open(path: String, method: String): HttpURLConnection {
        val c = URL(base + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 60_000 // free Render servers can take ~50s to wake up
        c.readTimeout = 60_000
        c.setRequestProperty("Accept", "application/json")
        return c
    }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try { JSONObject(text).optString("error") } catch (e: Exception) { "" }
            throw IOException(if (msg.isNullOrBlank()) "সার্ভারে সমস্যা ($code)" else msg)
        }
        return text
    }

    private fun parse(o: JSONObject) = Entry(
        id = o.optString("_id"),
        date = o.optString("date"),
        name = o.optString("name"),
        amount = if (o.isNull("amount")) null else o.optDouble("amount"),
        amountText = o.optString("amountText")
    )
}
