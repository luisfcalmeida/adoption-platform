import { useMemo } from 'react'
import qrcode from 'qrcode-generator'

/**
 * The otpauth link as a QR code, drawn here as SVG: nothing is sent to another site, no image is loaded, and no
 * HTML is inserted (the CSP allows none of those).
 */
export function QrCode({ value, label }: { value: string; label: string }) {
  const { size, path } = useMemo(() => {
    const code = qrcode(0, 'M')
    code.addData(value)
    code.make()
    const count = code.getModuleCount()
    const squares: string[] = []
    for (let row = 0; row < count; row++) {
      for (let col = 0; col < count; col++) {
        if (code.isDark(row, col)) {
          squares.push(`M${col + 4} ${row + 4}h1v1h-1z`)
        }
      }
    }
    return { size: count + 8, path: squares.join('') }
  }, [value])

  return (
    <svg className="qr" viewBox={`0 0 ${size} ${size}`} role="img" aria-label={label} shapeRendering="crispEdges">
      <rect width={size} height={size} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  )
}
