# Splitworse design system

The code is the source of truth: `app/src/main/java/com/splitworse/app/ui/theme/`.

## Principles
- Identity: **Ink** (#111114) + **Lime** (#D4FF3F) + **Violet** (#6C47FF). Warm paper canvas (#F4F3EE; dark #0A0A0C). No decorative gradients.
- Lime is the signature: main buttons, the + button, highlights. Text on lime is always ink.
- The ink "hero" card carries the money: one big number (lime = owed, coral = owe).
- Font: DM Sans (OFL, licence in assets/licenses). Heavy, tightly tracked headlines; relaxed body.
- Floating ink tab bar: Home · Activity · + · Search · You. + opens a quick-add sheet.
- Friends get initials avatars with a colour fixed to their name; you are always lime.
- Categories: pastel tile + saturated glyph from our own icon set (`AppIcons`, 1.75 stroke).
- Glass (real blur, Haze) only on the top bars. Confetti when a payment leaves you all square.
- Every change gets feedback (ink snackbar); deletes offer Undo.

## Tokens
| Token | Light | Dark |
|---|---|---|
| Canvas | #F4F3EE | #0A0A0C |
| Panel | #FFFFFF | #18181C |
| Text | #111114 | #F5F5F2 |
| Secondary text | #66666E | #9C9CA6 |
| Interactive (violet) | #6C47FF | #A38FFF |
| Owed | #0B8A55 | #4ADE9B |
| Owe | #D7263D | #FF7A70 |

Type: large title 34 bold, title 20/17 semibold, body 17/15, footnote 13, caption 12.
Spacing: 4 · 8 · 12 · 16 · 24 · 32. Screen margin 16.
Radii: fields/chips 14 · cards 24 · hero 28 · sheets 28 · dialogs 32 · pills fully round · icon tiles 32% of size.
Touch targets: ≥ 48dp (icon buttons 40dp visual inside 48dp).

## Motion
- Screen push: 420 ms, cubic-bezier(0.32, 0.72, 0, 1). New screen slides in fully; old one moves ¼ width left and dims to 60%. Back and Android's predictive back swipe play it in reverse.
- Press: everything tappable springs to 97% scale.
- Nothing animates while idle.

## App icon
An S drawn as two half-loops: lime on top, violet below (one bill, two shares), on ink. Monochrome version for Android 13+ themed icons; white version for notifications.
