/** A mended road under a pin. Used on the sign-in and registration pages. */
export function StreetPicture({ className = '' }: { className?: string }) {
  return (
    <svg viewBox="0 0 480 300" className={className} aria-hidden="true" preserveAspectRatio="xMidYMax slice">
      <path fill="#1c61b8" d="M0 150h44v-46h52v30h38V74h58v58h44v-32h60v44h36V90h56v40h40v-22h52v192H0Z" />
      <path fill="#083a7a" d="M0 196h480v104H0Z" />
      <path fill="#17202e" d="M150 196h180l110 104H40Z" />
      <path fill="#f3f4f6" d="M237 204h6l1 16h-8Zm-2 28h10l2 22h-14Zm-3 36h16l2 32h-20Z" />
      <path fill="#39465a" d="m281 246 34-5 30 7 8 15-27 11-37-3-15-12Z" />
      <path fill="none" stroke="#f3f4f6" strokeWidth="2" strokeDasharray="6 5" d="m281 246 34-5 30 7 8 15-27 11-37-3-15-12Z" />
      <path fill="#fff" d="M315 98c-31 0-56 25-56 55 0 41 56 100 56 100s56-59 56-100c0-30-25-55-56-55Z" />
      <path fill="none" stroke="#0b4ea2" strokeWidth="13" strokeLinecap="round" strokeLinejoin="round" d="m291 153 18 18 32-35" />
    </svg>
  )
}
