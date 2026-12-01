// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

/**
 * Cloud Functions of JDRNexus (DATA_ARCHITECTURE.md, section 9).
 *
 * Firestore never deletes a document's sub-collections with it, and the app cannot delete them:
 * the security rules forbid deleting dice rolls and activities, and once a group is deleted no
 * client is a member of it anymore. These functions run on the server, with the Admin SDK, which
 * the security rules do not apply to. Firestore starts them by itself after the deletion.
 */

const { setGlobalOptions } = require("firebase-functions/v2");
const { onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");

initializeApp();

// The Firestore database is in the eur3 multi-region (firebase.json).
setGlobalOptions({ region: "europe-west1" });

/**
 * When a campaign group is deleted, deletes everything stored under it (dice_rolls, activities,
 * gm_data, gm_lore, sessions and any later sub-collection) and its public Map listing,
 * map_sessions/{groupId}, which is a top-level document whose id is the group id.
 */
exports.deleteGroupData = onDocumentDeleted("campaign_groups/{groupId}", async (event) => {
  const db = getFirestore();
  const groupId = event.params.groupId;
  await db.recursiveDelete(db.doc(`campaign_groups/${groupId}`));
  await db.doc(`map_sessions/${groupId}`).delete();
});

/**
 * When an invitation is deleted (its group was deleted, or its code was regenerated), deletes its
 * redemptions sub-collection.
 */
exports.deleteInvitationData = onDocumentDeleted("invitations/{code}", async (event) => {
  const db = getFirestore();
  await db.recursiveDelete(db.doc(`invitations/${event.params.code}`));
});
