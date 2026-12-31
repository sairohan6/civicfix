import type { Place } from '../../api/reports'

/** A report that was started and not sent. It stays on this device, for this person. */
export interface Draft {
  categoryId: string
  description: string
  place: Place | null
  /** Kept too: if the first try did reach the server, sending again after a reload makes no duplicate. */
  idempotencyKey: string
  savedAt: number
}

const maxAgeMs = 7 * 24 * 60 * 60 * 1000
const keyOf = (userId: number) => `civicfix-draft-${userId}`

export function newDraft(): Draft {
  return { categoryId: '', description: '', place: null, idempotencyKey: crypto.randomUUID(), savedAt: Date.now() }
}

export function loadDraft(userId: number): Draft | null {
  try {
    const draft = JSON.parse(localStorage.getItem(keyOf(userId)) ?? 'null') as Draft | null
    return draft && Date.now() - draft.savedAt < maxAgeMs ? draft : null
  } catch {
    return null
  }
}

export function saveDraft(userId: number, draft: Draft) {
  try {
    localStorage.setItem(keyOf(userId), JSON.stringify({ ...draft, savedAt: Date.now() }))
  } catch {
    // Storage is full or blocked. The form still works; it only does not survive a reload.
  }
}

export async function clearDraft(userId: number) {
  try {
    localStorage.removeItem(keyOf(userId))
  } catch {
    // Nothing was stored then.
  }
  await saveDraftPhotos(userId, [])
}

/** Photos are too large for localStorage, so they are in IndexedDB. */
export async function loadDraftPhotos(userId: number): Promise<File[]> {
  try {
    return (await inStore<File[] | undefined>('readonly', (store) => store.get(keyOf(userId)) as IDBRequest<File[] | undefined>)) ?? []
  } catch {
    return []
  }
}

export async function saveDraftPhotos(userId: number, photos: File[]) {
  try {
    await inStore('readwrite', (store): IDBRequest => (photos.length > 0 ? store.put(photos, keyOf(userId)) : store.delete(keyOf(userId))))
  } catch {
    // As above.
  }
}

function inStore<T>(mode: IDBTransactionMode, work: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    const opening = indexedDB.open('civicfix', 1)
    opening.onupgradeneeded = () => opening.result.createObjectStore('drafts')
    opening.onerror = () => reject(opening.error as Error)
    opening.onsuccess = () => {
      const database = opening.result
      const transaction = database.transaction('drafts', mode)
      const request = work(transaction.objectStore('drafts'))
      transaction.oncomplete = () => {
        database.close()
        resolve(request.result)
      }
      transaction.onabort = () => {
        database.close()
        reject(transaction.error as Error)
      }
    }
  })
}
