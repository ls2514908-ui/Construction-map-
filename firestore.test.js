const test = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'gen-lang-client-0405906288';
const DATABASE_ID = 'ai-studio-android-construc-eceff03d-785f-47a7-8353-254c58a0bf52';

const rules = fs.readFileSync('firestore.rules', 'utf8');

test('Firestore security rules for Construction Map users & separated profiles', async (t) => {
  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: '127.0.0.1',
      port: 8085,
      databaseId: DATABASE_ID,
    },
  });

  t.after(async () => {
    await testEnv.cleanup();
  });

  const validPastTime = () => new Date(Date.now() - 1000);

  await t.test('unauthenticated user cannot read or write users/alice', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(anonDb.doc('users/alice').get());
    await assertFails(
      anonDb.doc('users/alice').set({
        userId: 'alice',
        activeAccountType: 'CLIENTE',
        googleEmail: 'alice@example.com',
        displayName: 'Alice',
        clientProfileReady: true,
        contractorProfileReady: false,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
  });

  await t.test('owner can create, read, and update their own UserAccount (no list)', async () => {
    const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com' }).firestore();
    const ref = aliceDb.doc('users/alice');
    await assertSucceeds(
      ref.set({
        userId: 'alice',
        activeAccountType: 'CLIENTE',
        googleEmail: 'alice@example.com',
        displayName: 'Alice Garza',
        contactEmail: 'alice@empresa.mx',
        phone: '844 123 4567',
        zoneId: 'z_sanpatricio',
        zoneName: 'San Patricio',
        clientProfileReady: true,
        contractorProfileReady: false,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
    await assertSucceeds(ref.get());
    await assertFails(aliceDb.collection('users').get());

    // Switch to contractor profile cleanly
    await assertSucceeds(
      ref.update({
        activeAccountType: 'CONTRATISTA',
        contractorProfileReady: true,
        updatedAt: validPastTime(),
      })
    );

    // Reject immutable userId change
    await assertFails(
      ref.update({
        userId: 'bob',
        updatedAt: validPastTime(),
      })
    );

    // Reject unauthorized ADMIN role escalation
    await assertFails(
      ref.update({
        activeAccountType: 'ADMIN',
        updatedAt: validPastTime(),
      })
    );
  });

  await t.test('owner can create and read separated CLIENTE and CONTRATISTA profiles', async () => {
    const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com' }).firestore();
    await assertSucceeds(
      aliceDb.doc('users/alice/profiles/CLIENTE').set({
        userId: 'alice',
        profileType: 'CLIENTE',
        googleEmail: 'alice@example.com',
        contactEmail: 'alice@example.com',
        phone: '844 111 2233',
        fullName: 'Alice Garza',
        businessName: '',
        trade: 'ALBANILERIA',
        vehicle: 'MOTO_COMPACTO',
        zoneId: 'z_sanpatricio',
        zoneName: 'San Patricio',
        clabe: '',
        bio: '',
        profileCompleted: true,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
    await assertSucceeds(
      aliceDb.doc('users/alice/profiles/CONTRATISTA').set({
        userId: 'alice',
        profileType: 'CONTRATISTA',
        googleEmail: 'alice@example.com',
        contactEmail: 'contacto@garzaobra.mx',
        phone: '844 999 8877',
        fullName: 'Alice Garza',
        businessName: 'Garza Construcciones',
        trade: 'ALBANILERIA',
        vehicle: 'PICKUP_VAN',
        zoneId: 'z_republica',
        zoneName: 'República',
        clabe: '012078004512389014',
        bio: 'Obra residencial en Saltillo',
        profileCompleted: true,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
    await assertSucceeds(aliceDb.collection('users/alice/profiles').get());

    // Reject ADMIN profile creation
    await assertFails(
      aliceDb.doc('users/alice/profiles/ADMIN').set({
        userId: 'alice',
        profileType: 'ADMIN',
        googleEmail: 'alice@example.com',
        fullName: 'Alice',
        profileCompleted: true,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
  });

  await t.test('cross-user access is strictly denied', async () => {
    const bobDb = testEnv.authenticatedContext('bob', { email: 'bob@example.com' }).firestore();
    await assertFails(bobDb.doc('users/alice').get());
    await assertFails(bobDb.doc('users/alice/profiles/CLIENTE').get());
    await assertFails(bobDb.doc('users/alice/profiles/CONTRATISTA').get());
    await assertFails(bobDb.doc('users/alice/profiles/CLIENTE').delete());
    await assertFails(bobDb.doc('users/alice/posts/p1').get());
  });

  await t.test('owner posts accept permanent https:// downloadUrl and reject blob: URLs', async () => {
    const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com' }).firestore();
    const bobDb = testEnv.authenticatedContext('bob', { email: 'bob@example.com' }).firestore();

    await assertSucceeds(
      aliceDb.doc('users/alice/posts/p1').set({
        userId: 'alice',
        authorName: 'Alice Garza',
        authorRole: 'CONTRATISTA',
        type: 'REEL',
        title: 'Avance de losa',
        description: 'Colado en San Patricio',
        mediaUrl: 'https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0405906288.firebasestorage.app/o/p1.mp4?alt=media',
        mimeType: 'video/mp4',
        zoneName: 'San Patricio',
        isVideo: true,
        durationSec: 18,
        likes: 0,
        views: 1,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );

    await assertFails(
      aliceDb.doc('users/alice/posts/p_blob').set({
        userId: 'alice',
        authorName: 'Alice Garza',
        authorRole: 'CONTRATISTA',
        type: 'POST',
        title: 'Foto temporal',
        mediaUrl: 'blob:http://localhost/1234',
        isVideo: false,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );

    await assertFails(
      bobDb.doc('users/alice/posts/p2').set({
        userId: 'alice',
        authorName: 'Bob',
        authorRole: 'CLIENTE',
        type: 'POST',
        mediaUrl: 'https://example.com/x.jpg',
        isVideo: false,
        createdAt: validPastTime(),
        updatedAt: validPastTime(),
      })
    );
  });
});
