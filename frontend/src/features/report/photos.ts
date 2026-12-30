export const maxPhotos = 3
const maxBytes = 10 * 1024 * 1024
const shrinkAbove = 2 * 1024 * 1024
const maxSide = 2560

export interface PickedPhoto {
  id: string
  file: File
  previewUrl: string
}

export async function preparePhoto(file: File): Promise<PickedPhoto> {
  if (file.type !== 'image/jpeg' && file.type !== 'image/png') {
    throw new Error('Photos must be JPEG or PNG files.')
  }
  const ready = file.size > shrinkAbove ? await shrink(file) : file
  if (ready.size > maxBytes) throw new Error('This photo is over 10 MB. Choose a smaller one.')
  return { id: crypto.randomUUID(), file: ready, previewUrl: URL.createObjectURL(ready) }
}

/**
 * Makes the upload quick on mobile data. The server cleans and resizes every photo again, so if the
 * browser cannot do this the original is sent.
 */
async function shrink(file: File): Promise<File> {
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = url
    await image.decode()
    const scale = Math.min(1, maxSide / Math.max(image.naturalWidth, image.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(image.naturalWidth * scale)
    canvas.height = Math.round(image.naturalHeight * scale)
    const context = canvas.getContext('2d')
    if (!context) return file
    context.fillStyle = 'white'
    context.fillRect(0, 0, canvas.width, canvas.height)
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.88))
    return blob && blob.size < file.size ? new File([blob], 'photo.jpg', { type: 'image/jpeg' }) : file
  } catch {
    return file
  } finally {
    URL.revokeObjectURL(url)
  }
}
