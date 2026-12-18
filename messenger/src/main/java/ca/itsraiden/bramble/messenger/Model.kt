package ca.itsraiden.bramble.messenger

import org.json.JSONArray
import org.json.JSONObject

/** What the page says, in BRM's own terms. */
data class Chat(val id: String, val name: String, val last: String, val time: String, val unread: Boolean = false, val muted: Boolean = false, val face: String = "")
data class Part(val kind: String, val text: String = "", val note: String = "", val pic: String = "")
data class Message(val id: String, val line: Boolean = false, val mine: Boolean = false, val who: String = "", val parts: List<Part> = emptyList(), val quote: String = "", val time: String = "",
    val state: String = "", val edited: Boolean = false, val likes: String = "", val face: String = "") {
    val text get() = parts.mapNotNull { it.text.ifBlank { null } }.joinToString("\n")
}
data class Talk(val id: String, val title: String = "", val messages: List<Message> = emptyList(), val typing: Boolean = false, val closed: String = "", val hint: String = "", val files: Int = 0, val ready: Boolean = false)
data class Someone(val name: String, val number: String, val on: Boolean = false, val face: String = "")
data class People(val rows: List<Someone> = emptyList(), val to: String = "", val group: Boolean = false, val next: Boolean = false, val naming: Boolean = false, val picked: List<String> = emptyList(), val none: Boolean = false)
data class Question(val title: String, val text: String, val yes: String, val no: String)

object Read {
    private fun <T> JSONArray?.each(f: (JSONObject) -> T) = if (this == null) emptyList() else List(length()) { optJSONObject(it) }.filterNotNull().map(f)
    private fun JSONArray?.words() = if (this == null) emptyList() else List(length()) { optString(it) }
    fun chats(a: JSONArray?) = a.each { Chat(it.optString("id"), it.optString("name"), it.optString("last"), it.optString("time"), it.optBoolean("unread"), it.optBoolean("muted"), it.optString("face")) }.filter { it.id.isNotEmpty() }
    /** Pictures are named afresh each time the page opens, so they aren't kept. */
    fun keep(l: List<Chat>) = JSONArray().apply { l.forEach { c -> put(JSONObject().put("id", c.id).put("name", c.name).put("last", c.last).put("time", c.time).put("unread", c.unread).put("muted", c.muted)) } }.toString()
    fun talk(j: JSONObject) = Talk(j.optString("id"), j.optString("title"), j.optJSONArray("messages").each { m ->
        if (m.optString("kind") == "line") Message(m.optString("id"), line = true, parts = listOf(Part("text", m.optString("text"))))
        else Message(m.optString("id"), false, m.optBoolean("mine"), m.optString("who"), m.optJSONArray("parts").each { Part(it.optString("kind"), it.optString("text"), it.optString("note"), it.optString("pic")) },
            m.optString("quote"), m.optString("time"), m.optString("state"), m.optBoolean("edited"), m.optString("likes"), m.optString("face"))
    }, j.optBoolean("typing"), j.optString("closed"), j.optString("hint"), j.optInt("files"), j.optBoolean("ready"))
    fun people(j: JSONObject) = People(j.optJSONArray("rows").each { Someone(it.optString("name"), it.optString("number"), it.optBoolean("on"), it.optString("face")) },
        j.optString("to"), j.optBoolean("group"), j.optBoolean("next"), j.optBoolean("naming"), j.optJSONArray("picked").words(), j.optBoolean("none"))
    fun question(j: JSONObject) = if (j.optString("yes").isEmpty() && j.optString("no").isEmpty()) null else Question(j.optString("title"), j.optString("text"), j.optString("yes"), j.optString("no"))
}
