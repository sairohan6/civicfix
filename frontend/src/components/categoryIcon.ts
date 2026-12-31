import { Droplets, Lightbulb, MapPin, Trash2, TrafficCone, TreeDeciduous, Waves, Zap, type LucideIcon } from 'lucide-react'

/** Super admins can add and rename categories, so this goes by words and has a fallback. */
const icons: [RegExp, LucideIcon][] = [
  [/pothole|road|pavement|footpath/i, TrafficCone],
  [/\btree|branch|garden/i, TreeDeciduous],
  [/light|lamp/i, Lightbulb],
  [/wir|electr|cable/i, Zap],
  [/garbage|waste|trash|litter/i, Trash2],
  [/drain|sew/i, Waves],
  [/water|leak|pipe/i, Droplets],
]

export function categoryIcon(name: string): LucideIcon {
  return icons.find(([words]) => words.test(name))?.[1] ?? MapPin
}
