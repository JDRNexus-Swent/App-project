// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.util.CustomClassMapper
import com.google.firebase.storage.FirebaseStorage
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.time.Instant
import java.util.Base64
import java.util.Date
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.Shadows.shadowOf

/**
 * Shared helpers for every test class that talks to the Firestore emulator.
 *
 * Those tests need the emulator started with: firebase emulators:exec --only auth,firestore (add
 * functions for the tests of the Cloud Functions, see [emulatorProjectFirestore]).
 */
object FirebaseEmulatorTestUtils {

  /** Maximum time to wait for asynchronous Firebase operations in tests. */
  const val DEFAULT_TIMEOUT_MS = 5000L

  /**
   * Maximum time for the first Firestore request of the test run, which also sets up the client
   * (around 5 s on a cold emulator, more on a busy machine). See [warmUpOnce].
   */
  private const val WARM_UP_TIMEOUT_MS = 30_000L

  private var warmedUp = false

  private const val EMULATOR_APP_NAME = "EmulatorApp"
  private const val EMULATOR_PROJECT_APP_NAME = "EmulatorProjectApp"

  /** Project the emulators are started with (`firebase emulators:exec --project`). */
  private const val EMULATOR_PROJECT_ID = "demo-jdrnexus"
  private const val EMULATOR_HOST = "127.0.0.1"
  private const val EMULATOR_PORT = 8080
  private const val AUTH_EMULATOR_PORT = 9099
  private const val STORAGE_EMULATOR_PORT = 9199
  private const val FUNCTIONS_EMULATOR_PORT = 5001
  private const val PROBE_TIMEOUT_MS = 1_000

  /** Firestore refuses batches of more than 500 writes. */
  private const val MAX_BATCH_SIZE = 500

  /** Page size asked when listing a collection (the emulator may return smaller pages). */
  private const val MAX_LISTED_DOCUMENTS = 10_000

  /** Claims the Auth emulator expects in a custom token (its signature is not checked). */
  private const val CUSTOM_TOKEN_AUDIENCE =
      "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit"
  private const val CUSTOM_TOKEN_ISSUER = "test@emulator.iam.gserviceaccount.com"

  private const val TAG = "FirebaseEmulatorTestUtils"

  /**
   * Returns the default app's Firestore pointed to the emulator. Its requests come from the user
   * signed in through [getAuth] (the same default app the app code uses), so it is for tests that
   * sign in through the UI. Repository tests use [signInAs] instead.
   */
  fun getFirestore(): FirebaseFirestore {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    return emulatorFirestore(FirebaseApp.getInstance())
  }

  /**
   * Returns a Firestore instance on the emulator for the project the emulators are started with
   * (`demo-jdrnexus`), instead of the project of google-services.json that the other helpers use.
   * The Functions emulator only reacts to writes in its own project, so the tests of the Cloud
   * Functions write and read their data through this instance, with the *BypassingRules helpers.
   */
  fun emulatorProjectFirestore(): FirebaseFirestore {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val app =
        FirebaseApp.getApps(context).firstOrNull { it.name == EMULATOR_PROJECT_APP_NAME }
            ?: FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder(FirebaseApp.getInstance().options)
                    .setProjectId(EMULATOR_PROJECT_ID)
                    .build(),
                EMULATOR_PROJECT_APP_NAME,
            )
    return emulatorFirestore(app)
  }

  /**
   * Returns whether the Functions emulator accepts connections on its port (firebase.json). Lets
   * the tests of the Cloud Functions fail at once when the emulators were started without
   * `functions`, instead of waiting for a deletion that never comes.
   */
  fun isFunctionsEmulatorRunning(): Boolean =
      try {
        Socket().use {
          it.connect(InetSocketAddress(EMULATOR_HOST, FUNCTIONS_EMULATOR_PORT), PROBE_TIMEOUT_MS)
        }
        true
      } catch (e: IOException) {
        false
      }

  // Points the Firestore instance of [app] to the emulator, or aborts if it already uses a server.
  private fun emulatorFirestore(app: FirebaseApp): FirebaseFirestore {
    val firestore = FirebaseFirestore.getInstance(app)

    try {
      firestore.useEmulator(EMULATOR_HOST, EMULATOR_PORT)
    } catch (e: IllegalStateException) {
      // Safety net: abort if, for any reason, this instance is not pointing to the emulator.
      if (!firestore.firestoreSettings.host.contains(EMULATOR_HOST)) {
        throw IllegalStateException(
            "Firestore is not using the emulator! Aborting to prevent data loss.",
            e,
        )
      }
    }
    return firestore
  }

  /**
   * Returns a Firestore instance on the emulator whose requests come from the user [uid], so the
   * security rules see `request.auth.uid == uid`. Each user gets their own FirebaseApp (and so
   * their own Auth and Firestore), which lets one test act as several users at once.
   */
  fun signInAs(uid: String): FirebaseFirestore {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    val appName = "$EMULATOR_APP_NAME-$uid"
    val app =
        FirebaseApp.getApps(context).firstOrNull { it.name == appName }
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, appName)

    val auth =
        FirebaseAuth.getInstance(app).apply { useEmulator(EMULATOR_HOST, AUTH_EMULATOR_PORT) }
    if (auth.currentUser?.uid != uid) {
      val signIn = auth.signInWithCustomToken(unsignedCustomToken(uid))
      // Auth completes on the main looper, which this (test) thread must pump.
      runBlocking { pumpMainLooperUntil { signIn.isComplete } }
      check(signIn.isSuccessful) {
        "Sign-in of '$uid' on the Auth emulator failed: ${signIn.exception}"
      }
    }
    return emulatorFirestore(app).also { warmUpOnce(it, uid) }
  }

  /**
   * Sends the first Firestore request of the test run before any test times its own calls. That
   * request also sets up the client and takes most of [DEFAULT_TIMEOUT_MS] on its own, so without
   * this the first test of a class could time out depending on the test order. Reads the user's own
   * document, which the rules allow.
   */
  private fun warmUpOnce(firestore: FirebaseFirestore, uid: String) {
    if (warmedUp) return
    val read = firestore.collection("users").document(uid).get()
    runBlocking { pumpMainLooperUntil(WARM_UP_TIMEOUT_MS) { read.isComplete } }
    check(read.isSuccessful) { "First Firestore read on the emulator failed: ${read.exception}" }
    warmedUp = true
  }

  /**
   * Returns a Storage instance on the emulator for the user [uid], like [signInAs] for Firestore,
   * so a repository under test never reaches the real bucket. Storage requests cannot run under
   * Robolectric (TESTING.md, section 4.2): upload tests are instrumented.
   */
  fun storageAs(uid: String): FirebaseStorage {
    signInAs(uid)
    val app = FirebaseApp.getInstance("$EMULATOR_APP_NAME-$uid")
    return FirebaseStorage.getInstance(app).apply {
      useEmulator(EMULATOR_HOST, STORAGE_EMULATOR_PORT)
    }
  }

  // The Auth emulator accepts unsigned custom tokens, which lets a test choose the uid.
  private fun unsignedCustomToken(uid: String): String {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    // A JWT part is base64url-encoded JSON without padding.
    fun encode(json: JSONObject) = encoder.encodeToString(json.toString().toByteArray())
    val now = System.currentTimeMillis() / 1000
    val header = JSONObject().put("alg", "none").put("typ", "JWT")
    val payload =
        JSONObject()
            .put("uid", uid)
            .put("iat", now)
            .put("exp", now + 3600)
            .put("aud", CUSTOM_TOKEN_AUDIENCE)
            .put("iss", CUSTOM_TOKEN_ISSUER)
            .put("sub", CUSTOM_TOKEN_ISSUER)
    return "${encode(header)}.${encode(payload)}."
  }

  /**
   * Writes [data] (a map or a data class, converted like `DocumentReference.set` does) at the
   * document [documentPath], bypassing the security rules. For test setup only: the code under test
   * must go through a [signInAs] instance so the rules apply to it.
   */
  suspend fun writeBypassingRules(firestore: FirebaseFirestore, documentPath: String, data: Any) =
      writeAllBypassingRules(firestore, mapOf(documentPath to data))

  /**
   * Writes each value of [documents] at its document path, like [writeBypassingRules], in one
   * commit. For test setup that needs many documents. The emulator refuses a commit above
   * [MAX_BATCH_SIZE] writes, so callers keep [documents] within it; this function does not split.
   */
  suspend fun writeAllBypassingRules(firestore: FirebaseFirestore, documents: Map<String, Any>) {
    val writes = documents.map { (documentPath, data) ->
      val fields =
          toRestValue(CustomClassMapper.convertToPlainJavaTypes(data)).getJSONObject("mapValue")
      JSONObject().put("update", fields.put("name", documentName(firestore, documentPath)))
    }
    commitAsOwner(firestore, writes)
  }

  /**
   * Deletes the document [documentPath], bypassing the security rules. Its sub-collections are
   * kept, as with any Firestore delete. For tests where who deletes does not matter, such as the
   * tests of the Cloud Functions, which react to any deletion.
   */
  suspend fun deleteBypassingRules(firestore: FirebaseFirestore, documentPath: String) =
      commitAsOwner(
          firestore,
          listOf(JSONObject().put("delete", documentName(firestore, documentPath))),
      )

  /**
   * Makes [userId] a member of [groupIds] for the rules, which read `users/{uid}.groupIds`, by
   * writing that document bypassing the rules. For test setup only.
   */
  suspend fun writeUserGroupIdsBypassingRules(
      firestore: FirebaseFirestore,
      userId: String,
      vararg groupIds: String,
  ) = writeBypassingRules(firestore, "users/$userId", mapOf("groupIds" to groupIds.toList()))

  /**
   * The root document of the group [id], as GroupRepositoryFirestore writes it with the group: same
   * id and name, owned by the game master, of type GROUP_ROOT and shared with the group itself.
   */
  fun groupRootOf(id: String, gameMasterId: String, name: String) =
      JDRFile(
          id = id,
          name = name,
          ownerId = gameMasterId,
          sharedGroupsIds = listOf(id),
          type = DocumentType.GROUP_ROOT,
      )

  /**
   * Writes the group `campaign_groups/[id]`, bypassing the security rules. For test setup only.
   * [inviteCode] is written when given (CampaignGroup has no such field, so the group is written as
   * a map). With [withRoot], the group's root document ([groupRootOf]) is written too, in
   * `documents`: the class must then clear that collection in its tear down. [description] is the
   * group's description.
   */
  suspend fun writeGroupBypassingRules(
      firestore: FirebaseFirestore,
      id: String,
      gameMasterId: String,
      participantIds: List<String>,
      name: String = "The Sunken Crown",
      inviteCode: String? = null,
      withRoot: Boolean = false,
      description: String = "",
  ) {
    val group =
        mapOf(
            "id" to id,
            "name" to name,
            "description" to description,
            "gameMasterId" to gameMasterId,
            "participantIds" to participantIds,
        ) + listOfNotNull(inviteCode?.let { "inviteCode" to it })
    writeBypassingRules(firestore, "campaign_groups/$id", group)
    if (withRoot) {
      writeBypassingRules(firestore, "documents/$id", groupRootOf(id, gameMasterId, name))
    }
  }

  /**
   * Writes the group `campaign_groups/[id]` run by [gameMasterId] with [playerIds], and makes each
   * of them a member for the rules ([writeUserGroupIdsBypassingRules]). For test setup only: the
   * class must clear `campaign_groups` and `users` in its tear down.
   */
  suspend fun writeGroupWithMembersBypassingRules(
      firestore: FirebaseFirestore,
      id: String,
      gameMasterId: String,
      vararg playerIds: String,
  ) {
    val members = listOf(gameMasterId) + playerIds
    writeGroupBypassingRules(firestore, id, gameMasterId, members)
    for (userId in members) writeUserGroupIdsBypassingRules(firestore, userId, id)
  }

  /**
   * The `groupIds` field of `users/[userId]`, read as that user so the rules apply; null when the
   * document or the field is missing.
   */
  suspend fun userGroupIds(userId: String): Any? =
      signInAs(userId).collection("users").document(userId).get().await().get("groupIds")

  /**
   * Runs [action] (a Firestore request made through a [signInAs] instance, or through the
   * [signedOutFirestore] instance) and fails unless the security rules reject it with
   * PERMISSION_DENIED. Any other outcome fails: success, another Firestore error code (e.g.
   * NOT_FOUND), or another exception (e.g. an invalid id), so a request that fails for an unrelated
   * reason never passes as a rules denial. [case] names the request in the failure message, for
   * tests that check several requests in a row.
   */
  suspend fun assertPermissionDenied(case: String = "request", action: suspend () -> Unit) =
      assertFirestoreError(FirebaseFirestoreException.Code.PERMISSION_DENIED, case, action)

  /**
   * Runs [action] (a Firestore request, as for [assertPermissionDenied]) and fails unless it throws
   * a FirebaseFirestoreException with exactly [code]. Any other outcome fails: success, another
   * code, or another exception. Coroutine cancellation is rethrown, not counted as the expected
   * error. [case] names the request in the failure message.
   */
  suspend fun assertFirestoreError(
      code: FirebaseFirestoreException.Code,
      case: String = "request",
      action: suspend () -> Unit,
  ) {
    val failure =
        try {
          action()
          null
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          e
        }
    if (failure !is FirebaseFirestoreException || failure.code != code) {
      throw AssertionError("$case: expected $code, got: ${failure ?: "success"}", failure)
    }
  }

  /**
   * Ids of the documents of [collectionPath], in id order, bypassing the security rules. For test
   * checks on data that no client may list (e.g. invitations, redemptions).
   */
  suspend fun documentIdsBypassingRules(
      firestore: FirebaseFirestore,
      collectionPath: String,
  ): List<String> = documentNames(firestore, collectionPath).map { it.substringAfterLast('/') }

  // Full resource names of the documents of a collection, listed as the emulator's owner.
  private suspend fun documentNames(
      firestore: FirebaseFirestore,
      collectionPath: String,
  ): List<String> {
    val names = mutableListOf<String>()
    var pageToken = ""
    // The emulator returns the listing in pages, whatever the page size asked: follow them all.
    do {
      val url =
          "${restBase(firestore)}/$collectionPath?pageSize=$MAX_LISTED_DOCUMENTS" +
              if (pageToken.isEmpty()) "" else "&pageToken=$pageToken"
      val listing = JSONObject(checkNotNull(ownerRequest("GET", url)))
      val documents = listing.optJSONArray("documents") ?: JSONArray()
      (0 until documents.length()).mapTo(names) { documents.getJSONObject(it).getString("name") }
      pageToken = listing.optString("nextPageToken")
    } while (pageToken.isNotEmpty())
    return names
  }

  // Full resource name of a document, as the REST API expects it.
  private fun documentName(firestore: FirebaseFirestore, documentPath: String) =
      "projects/${firestore.app.options.projectId}/databases/(default)/documents/$documentPath"

  // Converts a plain Java value (output of CustomClassMapper) to a Firestore REST typed value.
  private fun toRestValue(value: Any?): JSONObject =
      when (value) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int,
        is Long -> JSONObject().put("integerValue", value.toString())
        is Float,
        is Double -> {
          val number = (value as Number).toDouble()
          // JSON has no NaN or Infinity: the REST API takes them as strings ("NaN", "Infinity").
          JSONObject().put("doubleValue", if (number.isFinite()) number else number.toString())
        }
        is String -> JSONObject().put("stringValue", value)
        is Timestamp ->
            JSONObject()
                .put(
                    "timestampValue",
                    Instant.ofEpochSecond(value.seconds, value.nanoseconds.toLong()).toString(),
                )
        is Date -> JSONObject().put("timestampValue", value.toInstant().toString())
        is GeoPoint ->
            JSONObject()
                .put(
                    "geoPointValue",
                    JSONObject().put("latitude", value.latitude).put("longitude", value.longitude),
                )
        is List<*> ->
            JSONObject()
                .put("arrayValue", JSONObject().put("values", JSONArray(value.map(::toRestValue))))
        is Map<*, *> -> {
          val fields = JSONObject()
          value.forEach { (key, item) -> fields.put(key as String, toRestValue(item)) }
          JSONObject().put("mapValue", JSONObject().put("fields", fields))
        }
        else -> throw IllegalArgumentException("Cannot write a value of type ${value::class}")
      }

  /**
   * Reads the document [documentPath] as [type] (a map or a data class, converted like
   * `DocumentSnapshot.toObject` does), bypassing the security rules, or null if it does not exist.
   * For test checks on what is really stored, whoever may read it.
   */
  suspend fun <T> readBypassingRules(
      firestore: FirebaseFirestore,
      documentPath: String,
      type: Class<T>,
  ): T? {
    val response =
        ownerRequest("GET", "${restBase(firestore)}/$documentPath", allowNotFound = true)
            ?: return null
    val fields = JSONObject(response).optJSONObject("fields") ?: JSONObject()
    val data = fields.keys().asSequence().associateWith { fromRestValue(fields.getJSONObject(it)) }
    // CustomClassMapper refuses the raw Map class, so a map is returned as it is.
    @Suppress("UNCHECKED_CAST") if (type == Map::class.java) return data as T
    return CustomClassMapper.convertToCustomClass(data, type, firestore.document(documentPath))
  }

  // Converts a Firestore REST typed value back to a plain Java value (inverse of toRestValue).
  private fun fromRestValue(value: JSONObject): Any? =
      when {
        value.has("booleanValue") -> value.getBoolean("booleanValue")
        value.has("integerValue") -> value.getString("integerValue").toLong()
        value.has("doubleValue") -> value.get("doubleValue").toString().toDouble()
        value.has("stringValue") -> value.getString("stringValue")
        value.has("timestampValue") ->
            Instant.parse(value.getString("timestampValue")).let {
              Timestamp(it.epochSecond, it.nano)
            }
        value.has("geoPointValue") ->
            value.getJSONObject("geoPointValue").let {
              GeoPoint(it.optDouble("latitude", 0.0), it.optDouble("longitude", 0.0))
            }
        value.has("arrayValue") -> {
          val values = value.getJSONObject("arrayValue").optJSONArray("values") ?: JSONArray()
          (0 until values.length()).map { fromRestValue(values.getJSONObject(it)) }
        }
        value.has("mapValue") -> {
          val fields = value.getJSONObject("mapValue").optJSONObject("fields") ?: JSONObject()
          fields.keys().asSequence().associateWith { fromRestValue(fields.getJSONObject(it)) }
        }
        else -> null // nullValue
      }

  // Sends [writes] in one commit with the emulator's "owner" token, which bypasses the rules.
  private suspend fun commitAsOwner(firestore: FirebaseFirestore, writes: List<JSONObject>) {
    if (writes.isEmpty()) return
    val body = JSONObject().put("writes", JSONArray(writes)).toString()
    ownerRequest("POST", "${restBase(firestore)}:commit", body)
  }

  // Base URL of the REST API of the emulator for the project of [firestore].
  private fun restBase(firestore: FirebaseFirestore) =
      "http://$EMULATOR_HOST:$EMULATOR_PORT/v1/${documentName(firestore, "").trimEnd('/')}"

  // Sends one HTTP request as the emulator's "owner" (unless [asOwner] is false) and returns the
  // response body; throws on error, except a 404 when [allowNotFound], which returns null.
  private suspend fun ownerRequest(
      method: String,
      url: String,
      body: String? = null,
      allowNotFound: Boolean = false,
      asOwner: Boolean = true,
  ): String? =
      withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
          connection.requestMethod = method
          if (asOwner) connection.setRequestProperty("Authorization", "Bearer owner")
          if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
          }
          val code = connection.responseCode
          if (allowNotFound && code == HttpURLConnection.HTTP_NOT_FOUND) return@withContext null
          val stream = if (code in 200..299) connection.inputStream else connection.errorStream
          val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
          check(code in 200..299) { "Emulator request $method $url failed ($code): $response" }
          response
        } finally {
          connection.disconnect()
        }
      }

  /**
   * Deletes the Auth account that [idToken] belongs to on the Auth emulator, without telling the
   * FirebaseAuth instance of this device: it keeps a session for an account that no longer exists.
   *
   * The account is named by its token, not by a project path: CI starts the emulator for the demo
   * project, which differs from the project id of google-services.json.
   */
  suspend fun deleteAuthAccountKeepingLocalSession(idToken: String) {
    val apiKey = FirebaseApp.getInstance().options.apiKey
    ownerRequest(
        "POST",
        "http://$EMULATOR_HOST:$AUTH_EMULATOR_PORT/identitytoolkit.googleapis.com/v1/" +
            "accounts:delete?key=$apiKey",
        JSONObject().put("idToken", idToken).toString(),
        // As the user: the emulator reads an owner request as an admin one, which needs a localId.
        asOwner = false,
    )
  }

  /**
   * Returns the default app's Firestore on the emulator with no user signed in, for tests of what
   * the rules refuse to signed-out clients. FirebaseAuth tells Firestore about the sign-out through
   * the main looper, which a runBlocking test does not run: the looper is run here, otherwise the
   * next request could still carry the token of a user signed in by an earlier test.
   */
  fun signedOutFirestore(): FirebaseFirestore {
    getAuth()
    shadowOf(Looper.getMainLooper()).idle()
    return getFirestore()
  }

  /**
   * Returns the default app's FirebaseAuth pointed to the Auth emulator and signed out. The default
   * app is used because the app code reads FirebaseAuth.getInstance(). The default app's Firestore
   * is pointed to the emulator too, so app code started by the test (e.g. JDRNexusApp) never
   * reaches the real project.
   */
  fun getAuth(): FirebaseAuth {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)
    emulatorFirestore(FirebaseApp.getInstance())
    return FirebaseAuth.getInstance().apply {
      useEmulator(EMULATOR_HOST, AUTH_EMULATOR_PORT)
      signOut()
    }
  }

  /**
   * To call from @After. Re-enables the network (a test may have disabled it), then empties the
   * given collections. Paths can be nested, e.g. "campaign_groups/<id>/dice_rolls". Throws if the
   * network cannot be re-enabled, so that the failure is visible here and not in the next tests of
   * the suite. Finally empties the local cache of every test client (see [clearClientCaches]).
   */
  suspend fun tearDown(firestore: FirebaseFirestore, vararg collectionPaths: String) {
    firestore.enableNetwork().await()
    collectionPaths.forEach { clearCollection(firestore, it) }
    clearClientCaches()
  }

  /**
   * Empties the local cache of every emulator client. The clients are reused from one test to the
   * next, and data written or deleted bypassing the rules never reaches their cache, so a listener
   * could first emit documents of an earlier test. The next [signInAs] gets a fresh instance.
   */
  private suspend fun clearClientCaches() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirebaseApp.getApps(context)
        .filter { it.name.startsWith(EMULATOR_APP_NAME) }
        .forEach { app ->
          val instance = FirebaseFirestore.getInstance(app)
          instance.terminate().await()
          instance.clearPersistence().await()
        }
  }

  /**
   * Deletes every document of a collection (in batches), bypassing the security rules so a test can
   * clean data that its users may not delete. Never throws: cleanup is best effort.
   */
  suspend fun clearCollection(firestore: FirebaseFirestore, collectionPath: String) {
    try {
      val deletes = documentNames(firestore, collectionPath).map { JSONObject().put("delete", it) }
      deletes.chunked(MAX_BATCH_SIZE).forEach { commitAsOwner(firestore, it) }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Cleanup of '$collectionPath' failed", e)
    }
  }

  /**
   * Suspends until [condition] is true, while actively pumping the Robolectric main looper.
   * Firebase callbacks are dispatched on the Android main thread, which would otherwise stay
   * blocked in a runBlocking test. Throws an AssertionError after [timeoutMs].
   */
  suspend fun pumpMainLooperUntil(
      timeoutMs: Long = DEFAULT_TIMEOUT_MS,
      timeoutMessage: () -> String = { "Timeout waiting for condition." },
      condition: suspend () -> Boolean,
  ) {
    val startTime = System.currentTimeMillis()
    while (System.currentTimeMillis() - startTime < timeoutMs) {
      shadowOf(Looper.getMainLooper()).idle()
      if (condition()) return
      delay(50)
    }
    throw AssertionError(timeoutMessage())
  }

  /**
   * Runs [block] (a repository call) in the background while pumping the main looper, where
   * Firebase delivers its callbacks, and returns its result. Fails with an AssertionError if it
   * does not complete within [timeoutMs], e.g. a write left waiting for the server while offline.
   */
  suspend fun <T> runAndPumpMainLooper(
      operationName: String,
      timeoutMs: Long = DEFAULT_TIMEOUT_MS,
      block: suspend () -> T,
  ): T {
    val operation = CoroutineScope(Dispatchers.Default).async { block() }
    try {
      pumpMainLooperUntil(
          timeoutMs = timeoutMs,
          timeoutMessage = { "$operationName did not complete within $timeoutMs ms" },
      ) {
        operation.isCompleted
      }
    } catch (e: AssertionError) {
      operation.cancel()
      throw e
    }
    shadowOf(Looper.getMainLooper()).idle()
    return operation.await()
  }
}

/**
 * Collects this Flow in a background coroutine while pumping the Robolectric main looper, and
 * returns the first value that satisfies [condition]. If the Flow throws (e.g. PERMISSION_DENIED),
 * the error is rethrown immediately.
 *
 * Atomic properties guarantee memory visibility between the collector (Dispatchers.Default) and the
 * test thread.
 */
suspend fun <T> Flow<T>.waitFor(
    timeoutMs: Long = FirebaseEmulatorTestUtils.DEFAULT_TIMEOUT_MS,
    condition: (T) -> Boolean,
): T {
  val latestValue = AtomicReference<T?>(null)
  val matchedValue = AtomicReference<T?>(null)
  val hasValue = AtomicBoolean(false)
  val isReady = AtomicBoolean(false)
  val errorRef = AtomicReference<Throwable?>(null)

  val job =
      CoroutineScope(Dispatchers.Default).launch {
        try {
          this@waitFor.collect {
            latestValue.set(it)
            hasValue.set(true)
            if (!isReady.get() && condition(it)) {
              matchedValue.set(it)
              isReady.set(true)
            }
          }
        } catch (e: Throwable) {
          errorRef.set(e)
        }
      }
  try {
    FirebaseEmulatorTestUtils.pumpMainLooperUntil(
        timeoutMs = timeoutMs,
        timeoutMessage = {
          "Timeout waiting for condition. Last value emitted: ${latestValue.get()}, " +
              "emitted at all: ${hasValue.get()}"
        },
    ) {
      errorRef.get()?.let { throw it }
      isReady.get()
    }
    @Suppress("UNCHECKED_CAST")
    return matchedValue.get() as T
  } finally {
    job.cancel()
  }
}
