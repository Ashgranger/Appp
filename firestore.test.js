const { describe, it, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const { createRequire } = require("node:module");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const rutRequire = createRequire(require.resolve("@firebase/rules-unit-testing"));
const firebase = rutRequire("firebase/compat/app");
rutRequire("firebase/compat/firestore");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

function serverTs() {
  return firebase.firestore.FieldValue.serverTimestamp();
}

function pastTimestamp(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

describe("Fevro Firestore Security Rules", () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: emulatorHost,
        port: emulatorPort,
        rules: fs.readFileSync("./firestore.rules", "utf8"),
      },
    });
  });

  after(async () => {
    if (testEnv) {
      await testEnv.cleanup();
    }
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  const aliceDb = () => testEnv.authenticatedContext("alice_uid").firestore();
  const unauthDb = () => testEnv.unauthenticatedContext().firestore();

  // --- Default Deny on Unused /users Paths ---

  it("denies all read and write access to unused /users paths and subcollections", async () => {
    const unauth = unauthDb();
    const alice = aliceDb();
    const created = serverTs();

    for (const db of [unauth, alice]) {
      await assertFails(db.collection("users").doc("alice_uid").get());
      await assertFails(
        db.collection("users").doc("alice_uid").set({
          userId: "alice_uid",
          displayName: "Alice",
          email: "alice@example.com",
          createdAt: created,
          updatedAt: created,
        })
      );
      await assertFails(
        db.collection("users").doc("alice_uid").collection("bookmarks").get()
      );
      await assertFails(
        db.collection("users").doc("alice_uid").collection("history").get()
      );
      await assertFails(
        db.collection("users").doc("alice_uid").collection("searchEngines").get()
      );
      await assertFails(
        db.collection("users").doc("alice_uid").collection("allowlist").get()
      );
      await assertFails(
        db
          .collection("users")
          .doc("alice_uid")
          .collection("customFilterRules")
          .get()
      );
    }
  });

  // --- Cloud Feedback (/feedback/{feedbackId} write-only drop-box) ---

  it("allows valid feedback create with serverTimestamp while denying reads, updates, deletes, backdated/future timestamps, and malformed payloads", async () => {
    const unauth = unauthDb();
    const alice = aliceDb();
    const fbRef = unauth.collection("feedback").doc("fb_public_01");

    // Valid Kotlin-aligned feedback create succeeds without sign-in using serverTimestamp()
    await assertSucceeds(
      fbRef.set({
        rating: 5,
        category: "Speed",
        message: "Love the PiP and offline mode!",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );

    // All client reads, listings, updates, and deletes are strictly denied (both unauth and auth)
    await assertFails(fbRef.get());
    await assertFails(unauth.collection("feedback").get());
    await assertFails(alice.collection("feedback").doc("fb_public_01").get());
    await assertFails(alice.collection("feedback").get());
    await assertFails(fbRef.update({ rating: 1, message: "Tampered" }));
    await assertFails(
      alice.collection("feedback").doc("fb_public_01").update({ rating: 1 })
    );
    await assertFails(fbRef.delete());
    await assertFails(alice.collection("feedback").doc("fb_public_01").delete());

    // Reject empty message
    await assertFails(
      unauth.collection("feedback").doc("fb_empty_msg").set({
        rating: 5,
        category: "Speed",
        message: "",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );

    // Reject extra ghost key / "id" field
    await assertFails(
      unauth.collection("feedback").doc("fb_ghost_01").set({
        id: "fb_ghost_01",
        rating: 4,
        category: "Bug",
        message: "Extra id key",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );

    // Reject out-of-range rating (0 and 6)
    await assertFails(
      unauth.collection("feedback").doc("fb_bad_rating_0").set({
        rating: 0,
        category: "Speed",
        message: "Too low",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );
    await assertFails(
      unauth.collection("feedback").doc("fb_bad_rating_6").set({
        rating: 6,
        category: "Speed",
        message: "Too high",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );

    // Reject invalid category enum
    await assertFails(
      unauth.collection("feedback").doc("fb_bad_cat").set({
        rating: 4,
        category: "NotARealCategory",
        message: "Invalid category",
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );

    // Reject forged backdated client timestamp (must be exact serverTimestamp == request.time)
    await assertFails(
      unauth.collection("feedback").doc("fb_past_ts").set({
        rating: 5,
        category: "General",
        message: "From the past",
        appVersion: "1.3",
        createdAt: pastTimestamp(5000),
      })
    );

    // Reject future timestamp
    await assertFails(
      unauth.collection("feedback").doc("fb_future_ts").set({
        rating: 5,
        category: "General",
        message: "From the future",
        appVersion: "1.3",
        createdAt: new Date(Date.now() + 60_000),
      })
    );

    // Reject oversized message (>2000 chars) and empty appVersion
    await assertFails(
      unauth.collection("feedback").doc("fb_oversized_msg").set({
        rating: 3,
        category: "UI & Layout",
        message: "x".repeat(2001),
        appVersion: "1.3",
        createdAt: serverTs(),
      })
    );
    await assertFails(
      unauth.collection("feedback").doc("fb_empty_ver").set({
        rating: 3,
        category: "UI & Layout",
        message: "Missing version",
        appVersion: "",
        createdAt: serverTs(),
      })
    );
  });
});
