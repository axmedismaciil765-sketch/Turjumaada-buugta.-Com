const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write books, pages, or glossary", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("book_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized Book",
        author: "Anon",
        sourceLanguage: "English",
        totalPages: 52,
        translatedPagesCount: 0,
        translationStyle: "LITERARY",
        hasLocalPdf: false,
        sampleBook: false,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner: atomic WriteBatch book + 52-page sample + glossary creation and partial updates succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const bookRef = aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_52");
  const page1Ref = bookRef.collection("pages").doc("page_1");
  const termRef = bookRef.collection("glossary").doc("term_1");

  const batch = aliceDb.batch();
  batch.set(bookRef, {
    userId: ALICE_UID,
    title: "Safarka Aqoonta & Xikmadda",
    author: "Dr. Samatar Warsame",
    sourceLanguage: "English",
    totalPages: 52,
    translatedPagesCount: 1,
    translationStyle: "LITERARY",
    hasLocalPdf: false,
    sampleBook: true,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(page1Ref, {
    userId: ALICE_UID,
    bookId: "book_52",
    pageNumber: 1,
    chapterTitle: "Cutubka 1",
    originalText: "True wisdom begins with reflection.",
    translatedSomaliText: "Xikmadda dhabta ahi waxay ka bilaabataa garasho.",
    meaningNotes: "Micno suugaaneed.",
    translated: true,
    createdAt: created,
    updatedAt: created,
  });
  batch.set(termRef, {
    userId: ALICE_UID,
    bookId: "book_52",
    sourceTerm: "Wisdom",
    somaliEquivalent: "Xikmad & Garasho",
    contextNote: "Erey suugaaneed",
    createdAt: created,
    updatedAt: created,
  });

  await assertSucceeds(batch.commit());

  // Partial update on page translation
  await assertSucceeds(
    page1Ref.update({
      translatedSomaliText: "Xikmadda dhabta ahi waxay ka bilaabataa is-xisaabin.",
      meaningNotes: "La saxay",
      translated: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update on book progress
  await assertSucceeds(
    bookRef.update({
      translatedPagesCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // List queries succeed for owner (including empty subcollection safety)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertSucceeds(bookRef.collection("pages").orderBy("pageNumber", "asc").get());
  await assertSucceeds(bookRef.collection("glossary").orderBy("sourceTerm", "asc").get());
});

test("Security bounds: reject cross-user access, shadow fields, immutable createdAt change, and invalid style", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const bookRef = aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_sec");
  await assertSucceeds(
    bookRef.set({
      userId: ALICE_UID,
      title: "Test Book",
      author: "Author",
      sourceLanguage: "English",
      totalPages: 52,
      translatedPagesCount: 0,
      translationStyle: "ACADEMIC",
      hasLocalPdf: false,
      sampleBook: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_sec").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("books").doc("book_sec").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt change rejected
  await assertFails(
    bookRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_ghost").set({
      id: "book_ghost",
      userId: ALICE_UID,
      title: "Ghost",
      author: "Author",
      sourceLanguage: "English",
      totalPages: 52,
      translatedPagesCount: 0,
      translationStyle: "LITERARY",
      hasLocalPdf: false,
      sampleBook: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid translationStyle rejected
  await assertFails(
    bookRef.update({
      translationStyle: "INVALID_STYLE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
