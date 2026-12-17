package com.candyai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Google Forms through the person's own token (the service "forms"): new forms and quizzes, more questions, a changed title,
 * and reading the questions with a summary of the responses. The words of the questions are read by [FormsLogic].
 * Nothing here deletes a form, a question or a response.
 */
internal object GoogleForms {
    private const val API = "https://forms.googleapis.com/v1/forms"

    private fun editLink(id: String) = "https://docs.google.com/forms/d/$id/edit"

    private suspend fun token(ctx: Context): String? = Integrations.token(ctx, "forms")

    /** The questions as Candy wrote them, or the reason they are wrong (shown to the person like any Google error). */
    private fun spec(body: String): FormsLogic.Spec = try {
        FormsLogic.parse(body)
    } catch (e: FormsLogic.Bad) {
        throw GoogleDocs.Failure("bad_request:" + e.why)
    }

    /** Why the questions cannot be read (shown on the card before the person presses "do it"), or null when they are fine. */
    fun problem(body: String): String? = try { FormsLogic.parse(body); null } catch (e: FormsLogic.Bad) { e.why }

    /** "5 questions (a quiz)" and the first titles, for the card. */
    fun preview(body: String): String = try {
        val s = FormsLogic.parse(body)
        "${s.questions.size}" + (if (s.quiz) " ✔quiz" else "") + "\n" + s.questions.take(4).mapIndexed { i, q -> "${i + 1}. ${q.title.take(60)}" }.joinToString("\n") + if (s.questions.size > 4) "\n…" else ""
    } catch (_: FormsLogic.Bad) { "" }

    suspend fun create(ctx: Context, title: String, body: String): GoogleEdit.Done = withContext(Dispatchers.IO) {
        val parsed = spec(body)
        val token = token(ctx) ?: throw GoogleDocs.Failure("reconnect")
        val f = GoogleDocs.request(token, "POST", API, JSONObject().put("info", JSONObject().put("title", title).put("documentTitle", title)))
        val id = f.getString("formId")
        GoogleDocs.request(token, "POST", "$API/$id:batchUpdate", JSONObject().put("requests", FormsLogic.requests(parsed, 0, false)))
        val answer = f.optString("responderUri")
        val msg = ctx.getString(R.string.gedit_done_form_new) + if (answer.isNotBlank()) "\n" + ctx.getString(R.string.gedit_form_share, answer) else ""
        GoogleEdit.Done(msg, editLink(id), title)
    }

    suspend fun add(ctx: Context, id: String, body: String): GoogleEdit.Done = withContext(Dispatchers.IO) {
        val parsed = spec(body)
        val token = token(ctx) ?: throw GoogleDocs.Failure("reconnect")
        val form = GoogleDocs.request(token, "GET", "$API/$id", null)
        if (FormsLogic.itemCount(form) + parsed.questions.size > 200) throw GoogleDocs.Failure("bad_request:الفورم هيعدّي 200 سؤال")
        GoogleDocs.request(token, "POST", "$API/$id:batchUpdate", JSONObject().put("requests", FormsLogic.requests(parsed, FormsLogic.itemCount(form), FormsLogic.isQuiz(form))))
        GoogleEdit.Done(ctx.getString(R.string.gedit_done_form_add, parsed.questions.size), null)
    }

    suspend fun edit(ctx: Context, id: String, find: String, with: String): GoogleEdit.Done = withContext(Dispatchers.IO) {
        val token = token(ctx) ?: throw GoogleDocs.Failure("reconnect")
        val form = GoogleDocs.request(token, "GET", "$API/$id", null)
        val req = FormsLogic.editRequest(form, find, with) ?: throw GoogleDocs.Failure("nothing_found")
        GoogleDocs.request(token, "POST", "$API/$id:batchUpdate", JSONObject().put("requests", org.json.JSONArray().put(req)))
        GoogleEdit.Done(ctx.getString(R.string.gedit_done_form_edit), null)
    }

    /** The form with its responses as text for Candy: (title, text). */
    suspend fun read(ctx: Context, id: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val token = token(ctx) ?: throw GoogleDocs.Failure("reconnect")
        val form = GoogleDocs.request(token, "GET", "$API/$id", null)
        val responses = try {
            GoogleDocs.request(token, "GET", "$API/$id/responses?pageSize=200", null)
        } catch (e: GoogleDocs.Failure) {
            if (e.reason == "no_access") throw GoogleDocs.Failure("forms_responses") else throw e   // the responses permission is missing: connect again
        }
        form.optJSONObject("info")?.optString("title").orEmpty().ifBlank { "فورم" } to FormsLogic.summary(form, responses, editLink(id))
    }
}
