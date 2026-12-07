import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing/dist/index.cjs.js");

const PROJECT_ID = "gen-lang-client-0125479303";
const DATABASE_ID = "ai-studio-android-celestra-0791c9e3-fbf9-4e1c-9d31-67a449f4d7d9";
const OWNER_EMAIL = "obo001fj@gmail.com";

let testEnv;

function getNamedDb(context) {
  return context.firestore(DATABASE_ID);
}

before(async () => {
  const rules = fs.readFileSync(path.resolve("firestore.rules"), "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: "127.0.0.1",
      port: 8085,
      rules,
    },
  });
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test("Unauthenticated users cannot read or write Global Control, Creator Sessions, Audit Logs, or Installations", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = getNamedDb(ctx);
    await db.collection("system").doc("control").set({
      enabled: true,
      updatedBy: "owner-1",
      updatedAt: new Date(),
      lastCommand: "INIT",
    });
  });

  const unauth = getNamedDb(testEnv.unauthenticatedContext());
  await assertFails(unauth.collection("system").doc("control").get());
  await assertFails(
    unauth.collection("system").doc("control").set({
      enabled: false,
      updatedBy: "anon",
      updatedAt: new Date(),
    })
  );
  await assertFails(unauth.collection("creatorSessions").doc("owner-1").get());
  await assertFails(unauth.collection("auditLogs").doc("log-1").get());
  await assertFails(unauth.collection("users").doc("user-1").collection("installations").doc("inst-1").get());
});

test("Verified owner can activate Creator Session and toggle Global Shutdown / Reactivation", async () => {
  const ownerCtx = testEnv.authenticatedContext("owner-uid", {
    email: OWNER_EMAIL,
    email_verified: true,
  });
  const ownerDb = getNamedDb(ownerCtx);
  const now = new Date();
  const expires = new Date(Date.now() + 15 * 60 * 1000);

  await assertSucceeds(
    ownerDb.collection("creatorSessions").doc("owner-uid").set({
      uid: "owner-uid",
      active: true,
      activatedAt: now,
      expiresAt: expires,
    })
  );

  await assertSucceeds(
    ownerDb.collection("system").doc("control").set({
      enabled: false,
      updatedBy: "owner-uid",
      updatedAt: now,
      lastCommand: "SHUTDOWN",
      reason: "Global emergency shutdown by Creator",
    })
  );

  const afterShutdown = await assertSucceeds(ownerDb.collection("system").doc("control").get());
  assert.equal(afterShutdown.data().enabled, false);

  await assertSucceeds(
    ownerDb.collection("system").doc("control").set({
      enabled: true,
      updatedBy: "owner-uid",
      updatedAt: new Date(),
      lastCommand: "REACTIVATE",
      reason: "Global reactivation by Creator",
    })
  );

  const afterReactivate = await assertSucceeds(ownerDb.collection("system").doc("control").get());
  assert.equal(afterReactivate.data().enabled, true);

  await assertSucceeds(
    ownerDb.collection("auditLogs").doc("log-owner-1").set({
      action: "GLOBAL_REACTIVATE",
      uid: "owner-uid",
      email: OWNER_EMAIL,
      status: "SUCCESS",
      detail: "Reactivated via Creator session",
      createdAt: new Date(),
    })
  );
});

test("Unverified email spoofing owner address or regular non-admin user is denied from writing control or reading audit logs", async () => {
  const spoofedUnverified = testEnv.authenticatedContext("attacker-1", {
    email: OWNER_EMAIL,
    email_verified: false,
  });
  const attackerDb = getNamedDb(spoofedUnverified);

  await assertFails(
    attackerDb.collection("system").doc("control").set({
      enabled: false,
      updatedBy: "attacker-1",
      updatedAt: new Date(),
    })
  );
  await assertFails(
    attackerDb.collection("creatorSessions").doc("attacker-1").set({
      uid: "attacker-1",
      active: true,
      activatedAt: new Date(),
      expiresAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(attackerDb.collection("auditLogs").doc("log-owner-1").get());

  // Signed-in regular user CAN read system/control so installations synchronize globally,
  // but CANNOT write, delete, or list system collections.
  const regularUser = testEnv.authenticatedContext("guest-user-a", {
    email: "guest@example.com",
    email_verified: true,
  });
  const guestDb = getNamedDb(regularUser);
  await assertSucceeds(guestDb.collection("system").doc("control").get());
  await assertFails(guestDb.collection("system").get());
  await assertFails(guestDb.collection("system").doc("control").delete());
  await assertFails(
    guestDb.collection("system").doc("control").update({ enabled: false })
  );
});

test("Rejects Ghost Fields, Future Timestamps, and Audit Log Tampering", async () => {
  const ownerCtx = testEnv.authenticatedContext("owner-uid", {
    email: OWNER_EMAIL,
    email_verified: true,
  });
  const ownerDb = getNamedDb(ownerCtx);

  // Ghost field injection
  await assertFails(
    ownerDb.collection("system").doc("control").set({
      enabled: true,
      updatedBy: "owner-uid",
      updatedAt: new Date(),
      rogueField: "injected",
    })
  );

  // Future timestamp manipulation
  await assertFails(
    ownerDb.collection("system").doc("control").set({
      enabled: true,
      updatedBy: "owner-uid",
      updatedAt: new Date(Date.now() + 24 * 60 * 60 * 1000),
    })
  );

  // Audit log updates/deletes are immutable
  await assertFails(
    ownerDb.collection("auditLogs").doc("log-owner-1").update({ status: "DENIED" })
  );
  await assertFails(
    ownerDb.collection("auditLogs").doc("log-owner-1").delete()
  );
});

test("Multi-installation sync isolation: each user manages only their own installation heartbeats and createdAt is immutable", async () => {
  const userACtx = testEnv.authenticatedContext("user-a", {
    email: "a@example.com",
    email_verified: true,
  });
  const userBCtx = testEnv.authenticatedContext("user-b", {
    email: "b@example.com",
    email_verified: true,
  });
  const dbA = getNamedDb(userACtx);
  const dbB = getNamedDb(userBCtx);

  const created = new Date();
  await assertSucceeds(
    dbA.collection("users").doc("user-a").collection("installations").doc("device-a1").set({
      uid: "user-a",
      installationId: "device-a1",
      platform: "android",
      appVersion: "1.0",
      observedEnabled: true,
      lastSeenAt: created,
      createdAt: created,
    })
  );

  // Cross-user access denied
  await assertFails(
    dbB.collection("users").doc("user-a").collection("installations").doc("device-a1").get()
  );
  await assertFails(
    dbB.collection("users").doc("user-a").collection("installations").doc("device-a1").set({
      uid: "user-a",
      installationId: "device-a1",
      platform: "android",
      observedEnabled: false,
      lastSeenAt: new Date(),
      createdAt: created,
    })
  );

  // Owner updates heartbeat keeping createdAt immutable
  await assertSucceeds(
    dbA.collection("users").doc("user-a").collection("installations").doc("device-a1").update({
      observedEnabled: false,
      lastSeenAt: new Date(),
    })
  );

  // Changing createdAt fails
  await assertFails(
    dbA.collection("users").doc("user-a").collection("installations").doc("device-a1").update({
      createdAt: new Date(created.getTime() + 10000),
    })
  );
});
