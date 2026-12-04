import { useState } from 'react'
import { Button } from './Button'

const TOUR_KEY = 'gurukul_tour_seen_v1'

const STEPS = [
  {
    title: 'Courses, Materials & Code Sandbox',
    body: 'Browse courses, download teacher-shared PDFs/Markdown handouts, take course notes, and run Java/Python/C++/JS code.',
  },
  {
    title: 'Notes IDE & Instant Search',
    body: 'Organize Markdown notes in collapsible VS Code-style folders, use / Blocks, and search notes, handouts, and doubts instantly.',
  },
  {
    title: 'Attendance, Calendar & 1-on-1 Doubt Slots',
    body: 'Teachers mark Online/Offline attendance and calculate monthly marks; students book 15-minute 1-on-1 doubt slots directly onto their Calendar.',
  },
  {
    title: 'Chat, Notifications & Classroom Studio',
    body: 'Join course discussions or study groups, get notified via the navbar Bell, and collaborate on the live Whiteboard & Video room.',
  },
]

export function GuidedTour() {
  const [open, setOpen] = useState(false)
  const [step, setStep] = useState(0)

  const closeTour = () => {
    try {
      localStorage.setItem(TOUR_KEY, '1')
    } catch {
      // Ignore storage errors
    }
    setOpen(false)
    setStep(0)
  }

  return (
    <>
      <button
        type="button"
        onClick={() => {
          setStep(0)
          setOpen(true)
        }}
        className="hidden sm:inline-flex items-center rounded-lg border border-outline-variant bg-surface-low px-2.5 py-1.5 text-xs font-medium text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
      >
        ? Tour
      </button>

      {open && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-2xl border border-outline-variant bg-surface-lowest p-6 shadow-2xl space-y-4">
            <div className="flex items-center justify-between">
              <span className="font-mono text-xs font-semibold text-brand">
                Step {step + 1} of {STEPS.length}
              </span>
              <button
                type="button"
                onClick={closeTour}
                className="text-xs text-ink-muted hover:text-ink cursor-pointer"
              >
                Skip
              </button>
            </div>
            <h3 className="font-display text-lg font-bold text-ink">{STEPS[step].title}</h3>
            <p className="text-sm text-ink-muted leading-relaxed">{STEPS[step].body}</p>
            <div className="flex justify-between pt-2">
              <Button
                type="button"
                variant="outline"
                disabled={step === 0}
                onClick={() => setStep((s) => Math.max(0, s - 1))}
              >
                Back
              </Button>
              {step < STEPS.length - 1 ? (
                <Button type="button" onClick={() => setStep((s) => s + 1)}>
                  Next
                </Button>
              ) : (
                <Button type="button" onClick={closeTour}>
                  Finish
                </Button>
              )}
            </div>
          </div>
        </div>
      )}
    </>
  )
}
