/** Opens the phone's map app, or Google Maps in the browser. It gets only the place of the issue. */
export const directionsTo = ({ latitude, longitude }: { latitude: number; longitude: number }) =>
  `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`
