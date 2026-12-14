// Tries allowed and forbidden actions against firestore.rules in the local emulator.
// Run: cd rules-test && npm test
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, updateDoc, deleteDoc, writeBatch, serverTimestamp, Timestamp } from 'firebase/firestore';

let env;
const G = 'groups/g1';

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-splitworse',
    firestore: { rules: readFileSync('../firestore.rules', 'utf8'), host: '127.0.0.1', port: 8085 },
  });
});
after(() => env.cleanup());
beforeEach(() => env.clearFirestore());

const as = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();
const op = (a) => ({ a, kv: 1, c: 'ciphertext', t: serverTimestamp() });

/** alice creates g1 the way the app does: group doc + her member doc in one batch. */
async function aliceCreatesGroup() {
  const db = as('alice');
  const b = writeBatch(db);
  b.set(doc(db, G), { createdBy: 'alice', createdAt: serverTimestamp(), keyVersion: 1 });
  b.set(doc(db, `${G}/members/alice`), { joinedAt: serverTimestamp() });
  await assertSucceeds(b.commit());
}

async function aliceInvites(id, expiresInMs) {
  await assertSucceeds(setDoc(doc(as('alice'), `${G}/invites/${id}`), {
    createdBy: 'alice', expiresAt: Timestamp.fromMillis(Date.now() + expiresInMs),
  }));
}

test('creator can create a group and become its first member', aliceCreatesGroup);

test('cannot create a group in someone else\'s name', async () => {
  await assertFails(setDoc(doc(as('mallory'), G), { createdBy: 'alice', createdAt: serverTimestamp(), keyVersion: 1 }));
});

test('signed-out users can do nothing', async () => {
  await aliceCreatesGroup();
  await assertFails(getDoc(doc(anon(), G)));
  await assertFails(setDoc(doc(anon(), 'users/x'), { blob: 'x' }));
});

test('members read and append ops; strangers cannot', async () => {
  await aliceCreatesGroup();
  await assertSucceeds(setDoc(doc(as('alice'), `${G}/ops/o1`), op('alice')));
  await assertSucceeds(getDoc(doc(as('alice'), `${G}/ops/o1`)));
  await assertFails(getDoc(doc(as('mallory'), `${G}/ops/o1`)));
  await assertFails(getDoc(doc(as('mallory'), G)));
  await assertFails(setDoc(doc(as('mallory'), `${G}/ops/o2`), op('mallory')));
});

test('ops cannot be forged, edited or deleted', async () => {
  await aliceCreatesGroup();
  const db = as('alice');
  await assertFails(setDoc(doc(db, `${G}/ops/forged`), op('bob')));                         // pretending to be bob
  await assertFails(setDoc(doc(db, `${G}/ops/badtime`), { ...op('alice'), t: Timestamp.fromMillis(0) })); // fake time
  await assertFails(setDoc(doc(db, `${G}/ops/extra`), { ...op('alice'), plain: 'leak' }));   // extra fields
  await assertSucceeds(setDoc(doc(db, `${G}/ops/o1`), op('alice')));
  await assertFails(updateDoc(doc(db, `${G}/ops/o1`), { c: 'changed' }));
  await assertFails(deleteDoc(doc(db, `${G}/ops/o1`)));
});

test('joining needs a valid, unexpired invite', async () => {
  await aliceCreatesGroup();
  await assertFails(setDoc(doc(as('bob'), `${G}/members/bob`), { joinedAt: serverTimestamp() }));                 // no invite
  await assertFails(setDoc(doc(as('bob'), `${G}/members/bob`), { joinedAt: serverTimestamp(), inviteId: 'nope' })); // fake invite
  await aliceInvites('old', -1000);
  await assertFails(setDoc(doc(as('bob'), `${G}/members/bob`), { joinedAt: serverTimestamp(), inviteId: 'old' }));  // expired
  await aliceInvites('inv1', 7 * 24 * 3600 * 1000);
  await assertFails(setDoc(doc(as('bob'), `${G}/members/carol`), { joinedAt: serverTimestamp(), inviteId: 'inv1' })); // adding someone else
  await assertSucceeds(setDoc(doc(as('bob'), `${G}/members/bob`), { joinedAt: serverTimestamp(), inviteId: 'inv1' }));
  await assertSucceeds(setDoc(doc(as('bob'), `${G}/ops/b1`), op('bob')));      // now a member
  await assertSucceeds(getDoc(doc(as('bob'), `${G}/members/bob`)));            // can check own membership
});

test('only members can create invites', async () => {
  await aliceCreatesGroup();
  await assertFails(setDoc(doc(as('mallory'), `${G}/invites/x`), { createdBy: 'mallory', expiresAt: Timestamp.now() }));
});

test('members can remove members; removed people lose all access; strangers cannot remove', async () => {
  await aliceCreatesGroup();
  await aliceInvites('inv1', 3600 * 1000);
  await assertSucceeds(setDoc(doc(as('bob'), `${G}/members/bob`), { joinedAt: serverTimestamp(), inviteId: 'inv1' }));
  await assertSucceeds(setDoc(doc(as('alice'), `${G}/ops/o1`), op('alice')));
  await assertFails(deleteDoc(doc(as('mallory'), `${G}/members/bob`)));          // stranger can't remove
  await assertFails(updateDoc(doc(as('bob'), `${G}/members/bob`), { inviteId: 'x' })); // can't edit membership
  await assertSucceeds(deleteDoc(doc(as('alice'), `${G}/members/bob`)));         // alice removes bob
  await assertFails(getDoc(doc(as('bob'), `${G}/ops/o1`)));                       // bob can't read anymore
  await assertFails(setDoc(doc(as('bob'), `${G}/ops/b2`), op('bob')));           // or write
  await assertSucceeds(deleteDoc(doc(as('alice'), `${G}/members/alice`)));       // alice can leave
  await assertFails(getDoc(doc(as('alice'), G)));
  // ...and being the creator doesn't let her walk back in without an invite.
  await assertFails(setDoc(doc(as('alice'), `${G}/members/alice`), { joinedAt: serverTimestamp() }));
});

test('group doc: only keyVersion may change', async () => {
  await aliceCreatesGroup();
  await assertSucceeds(updateDoc(doc(as('alice'), G), { keyVersion: 2 }));
  await assertFails(updateDoc(doc(as('alice'), G), { createdBy: 'mallory' }));
});

test('key backups are private to their owner', async () => {
  await assertSucceeds(setDoc(doc(as('alice'), 'users/alice'), { salt: 's', blob: 'b' }));
  await assertSucceeds(getDoc(doc(as('alice'), 'users/alice')));
  await assertFails(getDoc(doc(as('mallory'), 'users/alice')));
  await assertFails(setDoc(doc(as('mallory'), 'users/alice'), { salt: 'x', blob: 'x' }));
});

test('update notice is readable when signed in, never writable from the app', async () => {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), 'config/app'), { latestVersionCode: 5 });
  });
  await assertSucceeds(getDoc(doc(as('alice'), 'config/app')));
  await assertFails(getDoc(doc(anon(), 'config/app')));
  await assertFails(setDoc(doc(as('alice'), 'config/app'), { latestVersionCode: 999 }));
});
