// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.group

import android.os.Looper
import com.github.se.jdrnexus.model.plannedSession.PlannedSession
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.Placement
import com.github.se.jdrnexus.utils.FirebaseEmulatorTestUtils
import com.github.se.jdrnexus.utils.waitFor
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Those tests use the Firestore emulator with the project security rules; start it with "firebase
 * emulators:exec --only auth,firestore"
 */
@RunWith(RobolectricTestRunner::class)
class GroupRepositoryFirestoreTest {

  private lateinit var repository: GroupRepository
  private lateinit var firestore: FirebaseFirestore

  companion object {
    // Defines the maximum time to wait for asynchronous Firebase operations in tests
    private const val DEFAULT_TIMEOUT_MS = FirebaseEmulatorTestUtils.DEFAULT_TIMEOUT_MS

    // The game master who creates the groups: the repository of most tests is signed in as them.
    private const val GM_ID = "gm1"

    // The group joined from the Map in the joinGroupFromMap tests, and the user who joins it.
    private const val MAP_GROUP_ID = "map-group"
    private const val JOINER_ID = "joiner1"
    private const val ONE_DAY_SECONDS = 86_400L
  }

  @Before
  fun setUp() {
    firestore = FirebaseEmulatorTestUtils.signInAs(GM_ID)
    repository = GroupRepositoryFirestore(firestore)
  }

  @After
  fun tearDown() {
    runBlocking {
      FirebaseEmulatorTestUtils.tearDown(
          firestore,
          "campaign_groups",
          "documents",
          "users",
          "invitations",
          "map_sessions",
          "campaign_groups/$MAP_GROUP_ID/sessions",
      )
    }
  }

  /** Tests the creation of a new uid and verifies that it not empty and unique */
  @Test
  fun testGetNewUid() {
    val uid1 = repository.getNewGroupId()
    val uid2 = repository.getNewGroupId()

    assertTrue("Generated UID should not be empty", uid1.isNotEmpty())
    assertNotEquals("Generated UIDs should be unique", uid1, uid2)
  }

  /** Tests the creation of a new group and verifies that it can be retrieved successfully. */
  @Test
  fun testCreateAndGetGroup() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "Test Campaign",
            description = "Epic Adventure",
            gameMasterId = GM_ID,
            // A new group has its game master as only participant (security rules).
            participantIds = listOf(GM_ID),
        )

    val createResult = repository.createGroup(group)
    assertTrue("createGroup should succeed", createResult.isSuccess)

    val getResult = repository.getGroup(groupId)
    assertTrue("getGroup should succeed", getResult.isSuccess)
    assertEquals("Fetched group should match created group", group, getResult.getOrNull())
  }

  /** Verifies that retrieving a non-existent group fails correctly. */
  @Test
  fun testGetGroup_NotFound() = runBlocking {
    val result = repository.getGroup("non_existent_group")
    assertTrue("getGroup should fail when group doesn't exist", result.isFailure)
    assertEquals("CampaignGroup not found in Firestore", result.exceptionOrNull()?.message)
  }

  /** Tests updating an existing group's metadata. */
  @Test
  fun testUpdateGroup() = runBlocking {
    val group = gmGroup()
    val groupId = group.id
    repository.createGroup(group)

    val updatedGroup = group.copy(name = "New Name", description = "New Desc")
    val updateResult = repository.updateGroup(updatedGroup)
    assertTrue("updateGroup should succeed", updateResult.isSuccess)

    val getResult = repository.getGroup(groupId)
    assertEquals("Group name should be updated", "New Name", getResult.getOrNull()?.name)
    assertEquals(
        "Group description should be updated",
        "New Desc",
        getResult.getOrNull()?.description,
    )
  }

  /** An image of [groupId] owned by the GM, written bypassing the rules; hidden there if asked. */
  private suspend fun writeGroupImage(groupId: String, id: String, isHidden: Boolean = false) =
      FirebaseEmulatorTestUtils.writeBypassingRules(
          firestore,
          "documents/$id",
          JDRFile(
              id = id,
              name = id,
              ownerId = GM_ID,
              sharedGroupsIds = listOf(groupId),
              placements = mapOf(groupId to Placement(groupId, isHidden)),
              type = DocumentType.IMAGE,
              content = "images/$GM_ID/$id",
          ),
      )

  /** The GM sets the cover, keeps it through a description edit, then removes it. */
  @Test
  fun setCoverImageSetsKeepsAndRemovesTheCover() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)
    val imageId = "${group.id}-image"
    writeGroupImage(group.id, imageId)

    assertTrue(repository.setCoverImage(group.id, imageId).isSuccess)
    assertEquals(imageId, repository.getGroup(group.id).getOrThrow().coverImageId)

    // Editing the description writes only the name and the description.
    assertTrue(repository.updateGroup(group.copy(description = "New Desc")).isSuccess)
    assertEquals(imageId, repository.getGroup(group.id).getOrThrow().coverImageId)

    assertTrue(repository.setCoverImage(group.id, "").isSuccess)
    assertEquals("", repository.getGroup(group.id).getOrThrow().coverImageId)
  }

  /** A hidden image is refused by the rules: the call fails and the group keeps no cover. */
  @Test
  fun setCoverImageFailsForAHiddenImage() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)
    val imageId = "${group.id}-hidden"
    writeGroupImage(group.id, imageId, isHidden = true)

    assertTrue(repository.setCoverImage(group.id, imageId).isFailure)
    assertEquals("", repository.getGroup(group.id).getOrThrow().coverImageId)
  }

  /** Creating a group also creates its root folder. */
  @Test
  fun testCreateGroup_alsoCreatesItsRootFile() = runBlocking {
    val group =
        CampaignGroup(
            id = UUID.randomUUID().toString(),
            name = "Campaign",
            gameMasterId = "gm1",
            participantIds = listOf("gm1"),
        )

    val result = repository.createGroup(group)

    assertTrue("createGroup should succeed", result.isSuccess)
    val root =
        firestore
            .collection("documents")
            .document(group.id)
            .get()
            .await()
            .toObject(JDRFile::class.java)
    assertEquals(
        JDRFile(
            id = group.id,
            name = "Campaign",
            ownerId = "gm1",
            sharedGroupsIds = listOf(group.id),
            type = DocumentType.GROUP_ROOT,
        ),
        root,
    )
  }

  /** Renaming a group renames its root folder too. */
  @Test
  fun testUpdateGroup_alsoRenamesItsRootFile() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)

    val result = repository.updateGroup(group.copy(name = "New Name"))

    assertTrue("updateGroup should succeed", result.isSuccess)
    val root =
        firestore
            .collection("documents")
            .document(group.id)
            .get()
            .await()
            .toObject(JDRFile::class.java)
    assertEquals("New Name", root?.name)
    assertEquals(DocumentType.GROUP_ROOT, root?.type)
  }

  /** If the root folder is missing, the whole update fails and the group keeps its old name. */
  @Test
  fun testUpdateGroup_withoutRootFile_changesNothing() = runBlocking {
    val group = gmGroup()
    // Written directly, without the root folder that createGroup would have added.
    FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "campaign_groups/${group.id}", group)

    val result = repository.updateGroup(group.copy(name = "New Name"))

    assertTrue("updateGroup should fail without a root folder", result.isFailure)
    assertEquals("Old Name", repository.getGroup(group.id).getOrNull()?.name)
  }

  /** A group of [GM_ID] alone, named [name], with a fresh id. */
  private fun gmGroup(name: String = "Old Name") =
      CampaignGroup(
          id = UUID.randomUUID().toString(),
          name = name,
          gameMasterId = GM_ID,
          participantIds = listOf(GM_ID),
      )

  /** A valid map listing, as the session save writes it, titled [title]. */
  private fun listingOf(title: String) =
      mapOf(
          "coordinates" to GeoPoint(46.52, 6.57),
          "geohash" to "u0k8",
          "dateTime" to Timestamp.now(),
          "title" to title,
          "gameMasterName" to "Alice",
          "description" to "",
          "availableSeats" to 3L,
          "placeName" to "EPFL",
      )

  /** The group's listing on the map gets its new name and description in the same update. */
  @Test
  fun updateGroupSetsTheListingTitleAndDescription() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "map_sessions/${group.id}",
        listingOf("Old Name"),
    )

    val result = repository.updateGroup(group.copy(name = "New Name", description = "New Desc"))

    assertTrue("updateGroup should succeed", result.isSuccess)
    val listing = firestore.collection("map_sessions").document(group.id).get().await()
    assertEquals("New Name", listing.getString("title"))
    assertEquals("New Desc", listing.getString("description"))
    assertEquals(3L, listing.getLong("availableSeats"))
  }

  /** The listing's title is cut to the 100 characters the map_sessions rule accepts. */
  @Test
  fun updateGroupCutsALongNameInTheListingTitle() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "map_sessions/${group.id}",
        listingOf("Old Name"),
    )
    val longName = "n".repeat(PlannedSession.MAX_TEXT_LENGTH + 1)

    val result = repository.updateGroup(group.copy(name = longName))

    assertTrue("updateGroup should succeed", result.isSuccess)
    val listing = firestore.collection("map_sessions").document(group.id).get().await()
    assertEquals(longName.take(PlannedSession.MAX_TEXT_LENGTH), listing.getString("title"))
  }

  /** A group without a planned session gets no listing from an update. */
  @Test
  fun updateGroupCreatesNoListingWhenThereIsNone() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)

    val result = repository.updateGroup(group.copy(description = "New Desc"))

    assertTrue("updateGroup should succeed", result.isSuccess)
    assertFalse(firestore.collection("map_sessions").document(group.id).get().await().exists())
  }

  /** The update writes only the name and description: a player added meanwhile stays. */
  @Test
  fun updateGroupKeepsParticipantsAddedMeanwhile() = runBlocking {
    val group = gmGroup()
    repository.createGroup(group)
    assertTrue(repository.addUserToGroup(group.id, "player1").isSuccess)

    // [group] still has the member list read before the player was added.
    val result = repository.updateGroup(group.copy(description = "New Desc"))

    assertTrue("updateGroup should succeed", result.isSuccess)
    val stored = repository.getGroup(group.id).getOrNull()
    assertEquals(listOf(GM_ID, "player1"), stored?.participantIds)
    assertEquals("New Desc", stored?.description)
  }

  private class BatchMocks(
      val firestore: FirebaseFirestore,
      val groupDoc: DocumentReference,
      val rootDoc: DocumentReference,
      val userDoc: DocumentReference,
      val batch: WriteBatch,
  )

  private fun buildBatchMocks(groupId: String, gameMasterId: String): BatchMocks {
    val firestoreMock = mockk<FirebaseFirestore>()
    val groupsMock = mockk<CollectionReference>()
    val documentsMock = mockk<CollectionReference>()
    val usersMock = mockk<CollectionReference>()
    val groupDocMock = mockk<DocumentReference>()
    val rootDocMock = mockk<DocumentReference>()
    val userDocMock = mockk<DocumentReference>()
    val batchMock = mockk<WriteBatch>()
    every { firestoreMock.collection("campaign_groups") } returns groupsMock
    every { firestoreMock.collection("documents") } returns documentsMock
    every { firestoreMock.collection("users") } returns usersMock
    every { groupsMock.document(groupId) } returns groupDocMock
    every { documentsMock.document(groupId) } returns rootDocMock
    every { usersMock.document(gameMasterId) } returns userDocMock
    every { firestoreMock.batch() } returns batchMock
    every { batchMock.commit() } returns Tasks.forResult(null)
    return BatchMocks(firestoreMock, groupDocMock, rootDocMock, userDocMock, batchMock)
  }

  /** The group, its root folder and the GM's user document go into one batch, one commit. */
  @Test
  fun testCreateGroup_writesGroupAndRootInOneBatch() = runBlocking {
    val group =
        CampaignGroup(
            id = "g1",
            name = "Campaign",
            gameMasterId = "gm1",
            participantIds = listOf("gm1"),
        )
    val mocks = buildBatchMocks(group.id, group.gameMasterId)
    every { mocks.batch.set(any(), any()) } returns mocks.batch
    every { mocks.batch.set(any(), any(), any<SetOptions>()) } returns mocks.batch

    val result = GroupRepositoryFirestore(mocks.firestore).createGroup(group)

    assertTrue(result.isSuccess)
    verify(exactly = 1) { mocks.batch.set(mocks.groupDoc, group) }
    verify(exactly = 1) {
      mocks.batch.set(
          mocks.rootDoc,
          JDRFile(
              id = "g1",
              name = "Campaign",
              ownerId = "gm1",
              sharedGroupsIds = listOf("g1"),
              type = DocumentType.GROUP_ROOT,
          ),
      )
    }
    verify(exactly = 1) { mocks.batch.set(mocks.userDoc, any(), any<SetOptions>()) }
    verify(exactly = 1) { mocks.batch.commit() }
    confirmVerified(mocks.batch)
  }

  /** Tests deleting an existing campaign group. */
  @Test
  fun testDeleteGroup() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "To Delete",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    repository.createGroup(group)

    val deleteResult = repository.deleteGroup(groupId)
    assertTrue("deleteGroup should succeed", deleteResult.isSuccess)

    val getResult = repository.getGroup(groupId)
    // The group is gone, not merely unreadable.
    assertEquals("CampaignGroup not found in Firestore", getResult.exceptionOrNull()?.message)
  }

  /** Deleting a group removes it from the groupIds of every member, and deletes its root. */
  @Test
  fun testDeleteGroup_removesItFromEveryMembersGroupIds() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    repository.createGroup(
        CampaignGroup(
            id = groupId,
            name = "Party",
            gameMasterId = "gm1",
            participantIds = listOf("gm1"),
        )
    )
    assertEquals(Result.success(Unit), repository.addUserToGroup(groupId, "player1"))

    val result = repository.deleteGroup(groupId)

    assertTrue("deleteGroup should succeed", result.isSuccess)
    for (userId in listOf("gm1", "player1")) {
      assertEquals(emptyList<String>(), FirebaseEmulatorTestUtils.userGroupIds(userId))
    }
    assertFalse(firestore.collection("documents").document(groupId).get().await().exists())
  }

  /** Deleting a group that does not exist (e.g. already deleted) succeeds and does nothing. */
  @Test
  fun deleteGroupSucceedsWhenTheGroupDoesNotExist() = runBlocking {
    val result = repository.deleteGroup(UUID.randomUUID().toString())

    assertEquals(Result.success(Unit), result)
  }

  /** A blank stored invite code is not an invitation: the group is still deleted. */
  @Test
  fun deleteGroupSucceedsWhenTheStoredInviteCodeIsBlank() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "Blank code",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    assertEquals(Result.success(Unit), repository.createGroup(group))
    // Corrupted invite code the app never writes, so it is written bypassing the rules.
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "campaign_groups/$groupId",
        mapOf(
            "name" to group.name,
            "description" to group.description,
            "gameMasterId" to GM_ID,
            "participantIds" to listOf(GM_ID),
            "inviteCode" to "",
        ),
    )

    val result = repository.deleteGroup(groupId)

    assertEquals(Result.success(Unit), result)
    assertNull(
        FirebaseEmulatorTestUtils.readBypassingRules(
            firestore,
            "campaign_groups/$groupId",
            Map::class.java,
        )
    )
    assertEquals(emptyList<String>(), FirebaseEmulatorTestUtils.userGroupIds(GM_ID))
  }

  /** Tests adding and removing users from a campaign group using the specific methods. */
  @Test
  fun testAddAndRemoveUserFromGroup() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "Party",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    repository.createGroup(group)

    // Add user: the group and the user's own list of groups change together.
    val addResult = repository.addUserToGroup(groupId, "player1")
    assertTrue("addUserToGroup should succeed", addResult.isSuccess)
    assertEquals(listOf(GM_ID, "player1"), repository.getGroup(groupId).getOrNull()?.participantIds)
    assertEquals(listOf(groupId), FirebaseEmulatorTestUtils.userGroupIds("player1"))

    // Remove user: both lists lose them, the game master stays.
    val removeResult = repository.removeUserFromGroup(groupId, "player1")
    assertTrue("removeUserFromGroup should succeed", removeResult.isSuccess)
    assertEquals(listOf(GM_ID), repository.getGroup(groupId).getOrNull()?.participantIds)
    assertEquals(emptyList<String>(), FirebaseEmulatorTestUtils.userGroupIds("player1"))
  }

  /** Tests real-time updates for a single campaign group. */
  @Test
  fun testGetGroupFlow() = runBlocking {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "Flow Group",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    repository.createGroup(group)

    val emittedGroup = repository.getGroupFlow(groupId).waitFor { it != null }
    assertEquals("Flow should emit the created group", group, emittedGroup)
  }

  /** Tests real-time synchronization of all groups a user is participating in. */
  @Test
  fun testGetUserGroups() = runBlocking {
    val userId = "user123"

    val group1 =
        CampaignGroup(
            id = UUID.randomUUID().toString(),
            name = "Group 1",
            gameMasterId = "gm1",
            participantIds = listOf(userId, "other"),
        )
    val group2 =
        CampaignGroup(
            id = UUID.randomUUID().toString(),
            name = "Group 2",
            gameMasterId = "gm1",
            participantIds = listOf(userId),
        )
    val groupOther =
        CampaignGroup(
            id = UUID.randomUUID().toString(),
            name = "Group 3",
            gameMasterId = "gm1",
            participantIds = listOf("other"),
        )

    // getUserGroups is under test, not the creation: the groups are written as they are stored.
    listOf(group1, group2, groupOther).forEach {
      FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "campaign_groups/${it.id}", it)
    }

    val userGroups =
        GroupRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs(userId))
            .getUserGroups(userId)
            .waitFor { it.size == 2 }

    assertEquals(setOf(group1, group2), userGroups.toSet())
  }

  /** Ensures that an empty list is emitted if a user has no active campaign groups. */
  @Test
  fun testGetUserGroups_Empty() = runBlocking {
    // Another user's group exists: the query must not return it.
    val dummy =
        CampaignGroup(
            id = "dummy",
            name = "dummy",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "campaign_groups/${dummy.id}", dummy)

    val emptyUserId = "empty_user_id"
    val userGroups =
        GroupRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs(emptyUserId))
            .getUserGroups(emptyUserId)
            .waitFor { true }
    assertEquals(emptyList<CampaignGroup>(), userGroups)
  }

  // ==========================================
  // EXCEPTION & ERROR HANDLING FOR GROUPS
  // ==========================================

  /**
   * Verifies that creating a group with invalid arguments (e.g. empty ID) is correctly caught and
   * returned as a failure, avoiding a hard crash.
   */
  @Test
  fun testCreateGroup_Exception() = runBlocking {
    // Empty ID throws IllegalArgumentException in Firebase
    val result = repository.createGroup(CampaignGroup(id = ""))
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /** Verifies that updating a group with an invalid ID returns a failure correctly. */
  @Test
  fun testUpdateGroup_Exception() = runBlocking {
    val result = repository.updateGroup(CampaignGroup(id = ""))
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /** Verifies that attempting to delete a group with an invalid ID is caught properly. */
  @Test
  fun testDeleteGroup_Exception() = runBlocking {
    val result = repository.deleteGroup("")
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /** Verifies that attempting to fetch a group with an invalid ID is caught properly. */
  @Test
  fun testGetGroup_Exception() = runBlocking {
    val result = repository.getGroup("")
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /**
   * Verifies that attempting to add a user to a group with an invalid group ID is caught properly.
   */
  @Test
  fun testAddUserToGroup_Exception() = runBlocking {
    val result = repository.addUserToGroup("", "user1")
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /**
   * Verifies that attempting to remove a user from a group with an invalid group ID is caught
   * properly.
   */
  @Test
  fun testRemoveUserFromGroup_Exception() = runBlocking {
    val result = repository.removeUserFromGroup("", "user1")
    // The failure is the invalid path, not any other error (e.g. a security rule).
    assertEquals(IllegalArgumentException::class.java, result.exceptionOrNull()?.javaClass)
  }

  /**
   * Tests that if a campaign group is corrupted in Firestore, the application does not crash. The
   * corrupt document is simply ignored in the emitted list.
   */
  @Test
  fun testGroupDeserializationError_IsCaught() = runBlocking {
    val corruptedData =
        hashMapOf(
            "name" to mapOf("invalid" to "type"), // Name should be a String, not a Map
            "participantIds" to listOf("corrupted_user"),
        )
    // A client can no longer write such a document (security rules): it stands for old data.
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "campaign_groups/corrupted_group",
        corruptedData,
    )

    // Listen to the groups. The catch block will log the error and ignore the corrupt group.
    val groups =
        GroupRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs("corrupted_user"))
            .getUserGroups("corrupted_user")
            .waitFor { true }

    assertEquals(emptyList<CampaignGroup>(), groups)
  }

  /**
   * Tests that single-group flow listeners correctly close the Flow and propagate Permission Denied
   * errors.
   */
  @Test
  fun testGroupFlow_PermissionDenied_WithMockK() = runBlocking {
    val firestoreMock = mockk<FirebaseFirestore>()
    val collectionMock = mockk<CollectionReference>()
    val documentMock = mockk<com.google.firebase.firestore.DocumentReference>()
    val registrationMock = mockk<ListenerRegistration>(relaxed = true)

    // Set up the default routing for the campaign_groups collection
    every { firestoreMock.collection("campaign_groups") } returns collectionMock
    every { collectionMock.document("access_denied_test") } returns documentMock

    // Intercept 'addSnapshotListener' and instantly trigger a PERMISSION_DENIED error
    every { documentMock.addSnapshotListener(any()) } answers
        {
          val listener = firstArg<EventListener<com.google.firebase.firestore.DocumentSnapshot>>()
          listener.onEvent(
              null, // No snapshot
              FirebaseFirestoreException(
                  "Simulated Permission Denied",
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
              ),
          )
          registrationMock
        }

    val mockRepository = GroupRepositoryFirestore(firestoreMock)

    try {
      mockRepository.getGroupFlow("access_denied_test").collect {}
      fail("Should have thrown an exception")
    } catch (e: Exception) {
      assertTrue(
          "Should throw permission denied",
          e.message?.contains("Simulated Permission Denied") == true,
      )
    }
  }

  /**
   * Tests that list-based snapshot listeners for groups correctly close the Flow and propagate
   * Permission Denied errors. We use MockK here because Firestore security rules cannot securely
   * target specific list queries without breaking normal behavior.
   */
  @Test
  fun testGroupListListeners_PermissionDenied_WithMockK() = runBlocking {
    val firestoreMock = mockk<FirebaseFirestore>()
    val collectionMock = mockk<CollectionReference>()
    val queryMock = mockk<Query>()
    val registrationMock = mockk<ListenerRegistration>(relaxed = true)

    // Set up the default routing for the campaign_groups collection
    every { firestoreMock.collection("campaign_groups") } returns collectionMock

    // Mocking the 'getUserGroups' query chain
    every { collectionMock.whereArrayContains("participantIds", "error_user_test") } returns
        queryMock

    // Intercept 'addSnapshotListener' and instantly trigger a PERMISSION_DENIED error
    every { queryMock.addSnapshotListener(any()) } answers
        {
          val listener = firstArg<EventListener<QuerySnapshot>>()
          listener.onEvent(
              null, // No snapshot
              FirebaseFirestoreException(
                  "Simulated Permission Denied",
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
              ),
          )
          registrationMock
        }

    // Initialize a separate repository instance injected with our mock
    val mockRepository = GroupRepositoryFirestore(firestoreMock)

    // Assert that getUserGroups correctly catches and propagates the error
    try {
      mockRepository.getUserGroups("error_user_test").collect {}
      fail("getUserGroups should have thrown an exception")
    } catch (e: Exception) {
      assertTrue(e.message?.contains("Simulated Permission Denied") == true)
    }
  }

  /**
   * Tests the reactivity of the user groups list. If a user is added to or removed from a campaign
   * group dynamically, the flow should instantly emit the updated list.
   */
  @Test
  fun testGetUserGroups_MembershipUpdates() = runBlocking {
    val userId = "dynamic_user"
    val group1 =
        CampaignGroup(
            id = UUID.randomUUID().toString(),
            name = "Initial Campaign",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID, userId),
        )
    val group2Id = UUID.randomUUID().toString()
    val group2 =
        CampaignGroup(
            id = group2Id,
            name = "Secret Campaign",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    // Starting state: the user is in group1 only, and their users document says so.
    FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "campaign_groups/${group1.id}", group1)
    FirebaseEmulatorTestUtils.writeBypassingRules(firestore, "campaign_groups/${group2.id}", group2)
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, userId, group1.id)
    // The game master is a member of both groups too (DATA_ARCHITECTURE.md §1.6): removing a
    // participant reads the group's documents, which the rules allow to members only.
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(
        firestore,
        GM_ID,
        group1.id,
        group2.id,
    )

    val latestList = AtomicReference(emptyList<CampaignGroup>())
    val hasEmitted = AtomicBoolean(false)

    // 2. Start collecting the flow in a background job, as the user whose groups change
    val userRepository = GroupRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs(userId))
    val job =
        launch(Dispatchers.Default) {
          userRepository.getUserGroups(userId).collect {
            latestList.set(it)
            hasEmitted.set(true)
          }
        }

    // Wait for the initial emission (User should only see group1)
    var startTime = System.currentTimeMillis()
    while (
        (!hasEmitted.get() || latestList.get().size != 1) &&
            System.currentTimeMillis() - startTime < DEFAULT_TIMEOUT_MS
    ) {
      shadowOf(Looper.getMainLooper()).idle()
      delay(50)
    }
    assertEquals("List should initially contain 1 group", 1, latestList.get().size)
    assertEquals("The group should be group1", group1.id, latestList.get().first().id)

    // 3. Action: the game master adds the user to the second group
    assertEquals(Result.success(Unit), repository.addUserToGroup(group2Id, userId))

    // Wait for the flow to react and emit the new list of size 2
    startTime = System.currentTimeMillis()
    while (
        latestList.get().size != 2 && System.currentTimeMillis() - startTime < DEFAULT_TIMEOUT_MS
    ) {
      shadowOf(Looper.getMainLooper()).idle()
      delay(50)
    }
    assertEquals("List should update to contain 2 groups", 2, latestList.get().size)
    assertTrue("Group 2 should now be present", latestList.get().any { it.id == group2Id })

    // 4. Action: the game master removes the user from the first group
    assertEquals(Result.success(Unit), repository.removeUserFromGroup(group1.id, userId))

    // Wait for the flow to react and emit the list of size 1 (only group2 remaining)
    startTime = System.currentTimeMillis()
    while (
        (latestList.get().size != 1 || latestList.get().first().id != group2Id) &&
            System.currentTimeMillis() - startTime < DEFAULT_TIMEOUT_MS
    ) {
      shadowOf(Looper.getMainLooper()).idle()
      delay(50)
    }
    assertEquals("List should drop to 1 group after removal", 1, latestList.get().size)
    assertEquals("The remaining group should be group2", group2Id, latestList.get().first().id)

    // Cleanup
    job.cancel()
  }

  // ==========================================
  // CASCADES ON THE GROUP'S DOCUMENTS (DATA_ARCHITECTURE.md §9)
  // ==========================================

  /** A group of [GM_ID] alone, created through the repository. */
  private suspend fun groupOfTheGameMaster(): String {
    val groupId = UUID.randomUUID().toString()
    val group =
        CampaignGroup(
            id = groupId,
            name = "Party",
            gameMasterId = GM_ID,
            participantIds = listOf(GM_ID),
        )
    assertEquals(Result.success(Unit), repository.createGroup(group))
    return groupId
  }

  /** A group of [GM_ID] with player1 and player2, created through the repository. */
  private suspend fun groupWithPlayers(): String {
    val groupId = groupOfTheGameMaster()
    listOf("player1", "player2").forEach {
      assertEquals(Result.success(Unit), repository.addUserToGroup(groupId, it))
    }
    return groupId
  }

  /** A document of [ownerId], at the root of their personal space, placed as [placements] says. */
  private fun sharedFile(
      id: String,
      ownerId: String,
      placements: Map<String, Placement>,
      type: DocumentType = DocumentType.TEXT,
  ) =
      JDRFile(
          id = id,
          ownerId = ownerId,
          type = type,
          sharedGroupsIds = placements.keys.toList(),
          placements = placements,
      )

  private suspend fun seedFiles(files: List<JDRFile>) =
      FirebaseEmulatorTestUtils.writeAllBypassingRules(
          firestore,
          files.associate { "documents/${it.id}" to it },
      )

  /**
   * The stored document [id], read bypassing the rules. Fails if it was deleted, or if its
   * placements and its sharedGroupsIds disagree.
   */
  private suspend fun storedFile(id: String): JDRFile {
    val file =
        FirebaseEmulatorTestUtils.readBypassingRules(
            firestore,
            "documents/$id",
            JDRFile::class.java,
        )
    checkNotNull(file) { "The document $id was deleted." }
    assertEquals("groups of $id", file.placements.keys, file.sharedGroupsIds.toSet())
    return file
  }

  @Test
  fun removeUserFromGroup_unsharesTheirDocumentsAndReattachesTheOthers() = runBlocking {
    val groupId = groupWithPlayers()
    val otherGroupId = "other-$groupId"
    seedFiles(
        listOf(
            // A folder of player1 at the root of the group, also shared in another group.
            sharedFile(
                "p1Folder",
                "player1",
                mapOf(groupId to Placement(groupId), otherGroupId to Placement(otherGroupId)),
                DocumentType.FOLDER,
            ),
            sharedFile("p1File", "player1", mapOf(groupId to Placement("p1Folder"))),
            sharedFile("p1Loose", "player1", mapOf(groupId to Placement(groupId))),
            // A sheet of player2 inside the folder of player1: it stays, moved to the group root.
            sharedFile("p2Sheet", "player2", mapOf(groupId to Placement("p1Folder"))),
            // A hidden folder of the GM, holding a hidden file of player1.
            sharedFile(
                "gmFolder",
                GM_ID,
                mapOf(groupId to Placement(groupId, true)),
                DocumentType.FOLDER,
            ),
            sharedFile("p1Hidden", "player1", mapOf(groupId to Placement("gmFolder", true))),
        )
    )

    val result = repository.removeUserFromGroup(groupId, "player1")

    assertEquals(Result.success(Unit), result)
    assertEquals(listOf(GM_ID, "player2"), repository.getGroup(groupId).getOrNull()?.participantIds)
    listOf("p1Folder", "p1File", "p1Loose", "p1Hidden").forEach {
      assertFalse("$it left the group", groupId in storedFile(it).placements)
    }
    assertEquals(mapOf(otherGroupId to Placement(otherGroupId)), storedFile("p1Folder").placements)
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("p2Sheet").placements)
    assertEquals(mapOf(groupId to Placement(groupId, true)), storedFile("gmFolder").placements)
  }

  @Test
  fun removeUserFromGroup_refusesWhenTooManyDocumentsWouldChange() = runBlocking {
    val groupId = groupWithPlayers()
    // 2 writes for the membership + 499 documents = 501 writes.
    seedFiles(
        (1..499).map { sharedFile("p1-$it", "player1", mapOf(groupId to Placement(groupId))) }
    )

    val result = repository.removeUserFromGroup(groupId, "player1")

    assertTrue(result.exceptionOrNull() is TooManyDocumentsException)
    assertEquals(
        listOf(GM_ID, "player1", "player2"),
        repository.getGroup(groupId).getOrNull()?.participantIds,
    )
    assertEquals(listOf(groupId), FirebaseEmulatorTestUtils.userGroupIds("player1"))
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("p1-1").placements)
  }

  @Test
  fun removeUserFromGroup_offlineFailsAndChangesNothing() = runBlocking {
    val groupId = groupWithPlayers()
    seedFiles(listOf(sharedFile("p1File", "player1", mapOf(groupId to Placement(groupId)))))

    firestore.disableNetwork().await()
    val result = repository.removeUserFromGroup(groupId, "player1")
    firestore.enableNetwork().await()

    assertEquals(
        FirebaseFirestoreException.Code.UNAVAILABLE,
        (result.exceptionOrNull() as? FirebaseFirestoreException)?.code,
    )
    assertEquals(
        listOf(GM_ID, "player1", "player2"),
        repository.getGroup(groupId).getOrNull()?.participantIds,
    )
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("p1File").placements)
  }

  @Test
  fun deleteGroup_unsharesEveryDocumentAndDeletesNone() = runBlocking {
    val groupId = groupWithPlayers()
    val otherGroupId = "other-$groupId"
    seedFiles(
        listOf(
            sharedFile(
                "gmFolder",
                GM_ID,
                mapOf(groupId to Placement(groupId, true)),
                DocumentType.FOLDER,
            ),
            sharedFile(
                "p1File",
                "player1",
                mapOf(
                    groupId to Placement("gmFolder", true),
                    otherGroupId to Placement(otherGroupId),
                ),
            ),
            sharedFile("p2File", "player2", mapOf(groupId to Placement(groupId))),
        )
    )

    val result = repository.deleteGroup(groupId)

    assertEquals(Result.success(Unit), result)
    assertEquals(emptyMap<String, Placement>(), storedFile("gmFolder").placements)
    assertEquals(mapOf(otherGroupId to Placement(otherGroupId)), storedFile("p1File").placements)
    assertEquals(emptyMap<String, Placement>(), storedFile("p2File").placements)
    assertNull(
        FirebaseEmulatorTestUtils.readBypassingRules(
            firestore,
            "documents/$groupId",
            Map::class.java,
        )
    )
  }

  @Test
  fun deleteGroup_refusesWhenTooManyDocumentsWouldChange() = runBlocking {
    val groupId = groupOfTheGameMaster()
    // The group, its root and the GM's groupIds (3 writes) + 498 documents = 501 writes.
    seedFiles((1..498).map { sharedFile("gm-$it", GM_ID, mapOf(groupId to Placement(groupId))) })

    val result = repository.deleteGroup(groupId)

    assertTrue(result.exceptionOrNull() is TooManyDocumentsException)
    assertEquals(groupId, repository.getGroup(groupId).getOrNull()?.id)
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("gm-1").placements)
  }

  @Test
  fun deleteGroup_offlineFailsAndChangesNothing() = runBlocking {
    val groupId = groupWithPlayers()
    seedFiles(listOf(sharedFile("p1File", "player1", mapOf(groupId to Placement(groupId)))))

    firestore.disableNetwork().await()
    val result = repository.deleteGroup(groupId)
    firestore.enableNetwork().await()

    assertEquals(
        FirebaseFirestoreException.Code.UNAVAILABLE,
        (result.exceptionOrNull() as? FirebaseFirestoreException)?.code,
    )
    assertEquals(groupId, repository.getGroup(groupId).getOrNull()?.id)
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("p1File").placements)
  }

  @Test
  fun removeUserFromGroup_countsTheReattachedDocumentsInTheLimit() = runBlocking {
    val groupId = groupWithPlayers()
    // 2 writes for the membership + 1 folder leaving + 498 documents reattached = 501 writes.
    seedFiles(
        listOf(
            sharedFile(
                "p1Folder",
                "player1",
                mapOf(groupId to Placement(groupId)),
                DocumentType.FOLDER,
            )
        ) +
            (1..498).map {
              sharedFile("p2-$it", "player2", mapOf(groupId to Placement("p1Folder")))
            }
    )

    val result = repository.removeUserFromGroup(groupId, "player1")

    assertTrue(result.exceptionOrNull() is TooManyDocumentsException)
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("p1Folder").placements)
    assertEquals(mapOf(groupId to Placement("p1Folder")), storedFile("p2-1").placements)
  }

  @Test
  fun removeUserFromGroup_succeedsAtExactlyTheLimit() = runBlocking {
    val groupId = groupWithPlayers()
    // 2 writes for the membership + 498 documents = 500 writes, the most one batch accepts.
    seedFiles(
        (1..498).map { sharedFile("p1-$it", "player1", mapOf(groupId to Placement(groupId))) }
    )

    val result = repository.removeUserFromGroup(groupId, "player1")

    assertEquals(Result.success(Unit), result)
    assertEquals(emptyMap<String, Placement>(), storedFile("p1-1").placements)
    assertEquals(emptyMap<String, Placement>(), storedFile("p1-498").placements)
  }

  @Test
  fun deleteGroup_countsTheInvitationInTheLimit() = runBlocking {
    val groupId = groupOfTheGameMaster()
    assertTrue(repository.createInvitation(groupId, GM_ID).isSuccess)
    // The group, its root, its invitation and the GM's groupIds (4 writes) + 497 documents = 501.
    seedFiles((1..497).map { sharedFile("gm-$it", GM_ID, mapOf(groupId to Placement(groupId))) })

    val result = repository.deleteGroup(groupId)

    assertTrue(result.exceptionOrNull() is TooManyDocumentsException)
    assertEquals(groupId, repository.getGroup(groupId).getOrNull()?.id)
    assertEquals(mapOf(groupId to Placement(groupId)), storedFile("gm-1").placements)
  }

  // ==========================================
  // JOINING FROM THE MAP
  // ==========================================

  // Seeds MAP_GROUP_ID, run by GM_ID (its only member), with its next session and, unless [listed]
  // is false, its listing, each with [seats] free seats and a session starting at [dateTime].
  private suspend fun seedMapGroup(
      seats: Long = 2,
      dateTime: Timestamp = Timestamp(Timestamp.now().seconds + ONE_DAY_SECONDS, 0),
      listed: Boolean = true,
  ) {
    FirebaseEmulatorTestUtils.writeGroupBypassingRules(
        firestore,
        MAP_GROUP_ID,
        GM_ID,
        listOf(GM_ID),
    )
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, GM_ID, MAP_GROUP_ID)
    FirebaseEmulatorTestUtils.writeBypassingRules(
        firestore,
        "campaign_groups/$MAP_GROUP_ID/sessions/next",
        mapOf("freeSeats" to seats, "dateTime" to dateTime, "showOnMap" to listed),
    )
    if (listed) {
      FirebaseEmulatorTestUtils.writeBypassingRules(
          firestore,
          "map_sessions/$MAP_GROUP_ID",
          listingOf("The Lantern Below") + mapOf("availableSeats" to seats, "dateTime" to dateTime),
      )
    }
  }

  private suspend fun storedSeats(path: String, field: String): Long? =
      (FirebaseEmulatorTestUtils.readBypassingRules(firestore, path, Map::class.java)?.get(field)
              as? Number)
          ?.toLong()

  private suspend fun storedParticipants(): Any? =
      FirebaseEmulatorTestUtils.readBypassingRules(
              firestore,
              "campaign_groups/$MAP_GROUP_ID",
              Map::class.java,
          )
          ?.get("participantIds")

  private fun joinerRepository() =
      GroupRepositoryFirestore(FirebaseEmulatorTestUtils.signInAs(JOINER_ID))

  /** Joining adds the user to the group and takes one seat of the listing and of the session. */
  @Test
  fun joinGroupFromMapAddsTheUserAndTakesASeat() = runBlocking {
    seedMapGroup(seats = 2)

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertTrue("joinGroupFromMap should succeed: $result", result.isSuccess)
    assertEquals(listOf(GM_ID, JOINER_ID), storedParticipants())
    assertEquals(listOf(MAP_GROUP_ID), FirebaseEmulatorTestUtils.userGroupIds(JOINER_ID))
    assertEquals(1L, storedSeats("map_sessions/$MAP_GROUP_ID", "availableSeats"))
    assertEquals(1L, storedSeats("campaign_groups/$MAP_GROUP_ID/sessions/next", "freeSeats"))
  }

  /** A user already in other groups joins too, and keeps those groups. */
  @Test
  fun joinGroupFromMapKeepsTheUsersOtherGroups() = runBlocking {
    seedMapGroup(seats = 2)
    FirebaseEmulatorTestUtils.writeUserGroupIdsBypassingRules(firestore, JOINER_ID, "other-group")

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertTrue("joinGroupFromMap should succeed: $result", result.isSuccess)
    assertEquals(
        listOf("other-group", MAP_GROUP_ID),
        FirebaseEmulatorTestUtils.userGroupIds(JOINER_ID),
    )
  }

  /** A listing without a free seat refuses the join with FULL and nothing changes. */
  @Test
  fun joinGroupFromMapFailsWithFullWhenNoSeatIsLeft() = runBlocking {
    seedMapGroup(seats = 0)

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertEquals(MapJoinError.FULL, (result.exceptionOrNull() as? MapJoinException)?.error)
    assertEquals(listOf(GM_ID), storedParticipants())
    assertEquals(0L, storedSeats("map_sessions/$MAP_GROUP_ID", "availableSeats"))
  }

  /** A group without a listing refuses the join with UNAVAILABLE and nothing changes. */
  @Test
  fun joinGroupFromMapFailsWithUnavailableWithoutAListing() = runBlocking {
    seedMapGroup(seats = 2, listed = false)

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertEquals(MapJoinError.UNAVAILABLE, (result.exceptionOrNull() as? MapJoinException)?.error)
    assertEquals(listOf(GM_ID), storedParticipants())
    assertEquals(2L, storedSeats("campaign_groups/$MAP_GROUP_ID/sessions/next", "freeSeats"))
  }

  /** A listing whose session has started refuses the join with UNAVAILABLE and nothing changes. */
  @Test
  fun joinGroupFromMapFailsWithUnavailableOnceTheSessionStarted() = runBlocking {
    seedMapGroup(seats = 2, dateTime = Timestamp(Timestamp.now().seconds - ONE_DAY_SECONDS, 0))

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertEquals(MapJoinError.UNAVAILABLE, (result.exceptionOrNull() as? MapJoinException)?.error)
    assertEquals(listOf(GM_ID), storedParticipants())
    assertEquals(2L, storedSeats("map_sessions/$MAP_GROUP_ID", "availableSeats"))
    assertEquals(2L, storedSeats("campaign_groups/$MAP_GROUP_ID/sessions/next", "freeSeats"))
  }

  /** A member who joins again succeeds and takes no seat. */
  @Test
  fun joinGroupFromMapIsASuccessForAMemberAndTakesNoSeat() = runBlocking {
    seedMapGroup(seats = 2)

    val result = repository.joinGroupFromMap(MAP_GROUP_ID, GM_ID)

    assertTrue("joinGroupFromMap should succeed: $result", result.isSuccess)
    assertEquals(listOf(GM_ID), storedParticipants())
    assertEquals(2L, storedSeats("map_sessions/$MAP_GROUP_ID", "availableSeats"))
    assertEquals(2L, storedSeats("campaign_groups/$MAP_GROUP_ID/sessions/next", "freeSeats"))
  }

  /**
   * A write Firestore refuses (here the session is missing) fails with NETWORK; nothing changes.
   */
  @Test
  fun joinGroupFromMapFailsWithNetworkWhenTheWriteFails() = runBlocking {
    seedMapGroup(seats = 2)
    FirebaseEmulatorTestUtils.deleteBypassingRules(
        firestore,
        "campaign_groups/$MAP_GROUP_ID/sessions/next",
    )

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, JOINER_ID)

    assertEquals(MapJoinError.NETWORK, (result.exceptionOrNull() as? MapJoinException)?.error)
    assertEquals(listOf(GM_ID), storedParticipants())
    assertEquals(2L, storedSeats("map_sessions/$MAP_GROUP_ID", "availableSeats"))
  }

  /** A blank user id fails with NOT_SIGNED_IN without reaching Firestore. */
  @Test
  fun joinGroupFromMapFailsWithNotSignedInForABlankUser() = runBlocking {
    seedMapGroup(seats = 2)

    val result = joinerRepository().joinGroupFromMap(MAP_GROUP_ID, " ")

    assertEquals(
        MapJoinError.NOT_SIGNED_IN,
        (result.exceptionOrNull() as? MapJoinException)?.error,
    )
    assertEquals(listOf(GM_ID), storedParticipants())
  }
}
