"""Draws PoetWrite's icons into src/main/resources/icons.

Each icon is drawn for its real size, 16 x 16 pixels, in the spirit of
Streamline's "Ultimate Colors" set: flat colour fills, a lighter highlight on
the upper left of the larger shapes, and a near-black outline. The drawings
are PoetWrite's own.

They're built for a normal-DPI screen, where a 16 px icon is 16 real pixels:
- The outline is exactly 1 px, and every straight edge sits on the middle of
  a pixel (x.5 coordinates), so it lands on one solid pixel instead of being
  smeared across two faint ones.
- Each icon has one idea and few parts: one note, two waves, plain boxes.
  There isn't room at 16 px for more.

Usage: python3 tools/make_icons.py [output folder]
"""
import math
import os
import sys

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'icons')

INK = '#191919'
S = f'stroke="{INK}" stroke-width="1" stroke-linecap="round" stroke-linejoin="round"'
P = {  # base, highlight
    'grey': ('#e3e3e3', '#ffffff'), 'yellow': ('#ffef5e', '#fff9bf'), 'red': ('#ff808c', '#ffbfc5'),
    'cyan': ('#66e1ff', '#c2f3ff'), 'green': ('#78eb7b', '#c9f7ca'), 'purple': ('#d480ff', '#eabfff'),
    'orange': ('#ffbc44', '#ffdda1'),
}


def svg(name, body):
    with open(os.path.join(OUT, name + '.svg'), 'w') as f:
        f.write('<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 16 16" height="16" width="16">\n')
        for part in body:
            f.write('  ' + part + '\n')
        f.write('</svg>\n')


def fill(d, colour, light=False):
    return f'<path fill="{P[colour][1 if light else 0]}" d="{d}"/>'


def outline(d):
    return f'<path d="{d}" {S}/>'


def shape(d, colour, highlight=None):
    """A filled shape with an outline, and optionally a lighter part inside."""
    out = [fill(d, colour)]
    if highlight:
        out.append(fill(highlight, colour, light=True))
    out.append(outline(d))
    return out


def box(x0, y0, x1, y1, colour, r=1, highlight=True):
    """A rounded rectangle between pixel centres, lit on its upper left."""
    d = (f'M{x0 + r} {y0}H{x1 - r}A{r} {r} 0 0 1 {x1} {y0 + r}V{y1 - r}A{r} {r} 0 0 1 {x1 - r} {y1}'
         f'H{x0 + r}A{r} {r} 0 0 1 {x0} {y1 - r}V{y0 + r}A{r} {r} 0 0 1 {x0 + r} {y0}Z')
    w, h = x1 - x0, y1 - y0
    lit = f'M{x0 + r} {y0}H{x0 + w * 0.7}L{x0} {y0 + h * 0.7}V{y0 + r}A{r} {r} 0 0 1 {x0 + r} {y0}Z' if highlight else None
    return shape(d, colour, lit)


def circle(cx, cy, r, colour, highlight=True):
    d = f'M{cx - r} {cy}A{r} {r} 0 1 0 {cx + r} {cy}A{r} {r} 0 1 0 {cx - r} {cy}Z'
    k = r * math.sqrt(0.5)
    lit = f'M{cx - k:.2f} {cy + k:.2f}A{r} {r} 0 0 1 {cx + k:.2f} {cy - k:.2f}Z' if highlight else None
    return shape(d, colour, lit)


# ---------------------------------------------------------------------------
# Menu

def page(lines):
    """A sheet with a folded corner and a few lines of text."""
    d = 'M2.5 2.5A1 1 0 0 1 3.5 1.5H9.5L12.5 4.5V13.5A1 1 0 0 1 11.5 14.5H3.5A1 1 0 0 1 2.5 13.5Z'
    lit = 'M2.5 2.5A1 1 0 0 1 3.5 1.5H9.5L10.5 2.5L2.5 10.5Z'
    return shape(d, 'grey', lit) + [outline('M9.5 1.5V4.5H12.5')] + [outline(l) for l in lines]


svg('new', page(['M4.5 6.5H8.5', 'M4.5 9.5H6.5'])
    + circle(11.5, 11.5, 3.5, 'green') + [outline('M11.5 9.5V13.5M9.5 11.5H13.5')])

svg('poem', page(['M4.5 6.5H7.5', 'M4.5 9.5H6.5'])
    + shape('M15 1C11.5 1.5 9 4.5 8.5 8.5L10 9.5C13.5 8 15 5 15 1Z', 'purple', 'M15 1C11.5 1.5 9 4.5 8.5 8.5L12 4.5Z')
    + [outline('M6.5 13.5L11.5 5.5')])

svg('open', shape('M1.5 3.5A1 1 0 0 1 2.5 2.5H6L7.5 4H13.5A1 1 0 0 1 14.5 5V13.5H1.5Z', 'orange')
    + shape('M1.5 13.5L3.5 7.5H15.5L13.5 13.5Z', 'yellow', 'M3.5 7.5H15.5L15 9H3Z'))


def floppy():
    return (shape('M1.5 2.5A1 1 0 0 1 2.5 1.5H11.5L14.5 4.5V13.5A1 1 0 0 1 13.5 14.5H2.5A1 1 0 0 1 1.5 13.5Z',
                  'cyan', 'M1.5 2.5A1 1 0 0 1 2.5 1.5H11.5L12.5 2.5L1.5 12.5Z')
            + box(4.5, 1.5, 10.5, 5.5, 'grey', r=0.5, highlight=False)
            + box(3.5, 8.5, 12.5, 14.5, 'grey', r=0.5, highlight=False))


svg('save', floppy())
svg('save-as', floppy()
    + shape('M15 9L9.5 14.5H7.5V12.5L13 7Z', 'yellow')
    + [outline('M12 8L14 10')])

svg('exit', box(1.5, 1.5, 8.5, 14.5, 'grey')
    + shape('M10.5 4.5L15 8L10.5 11.5V9.5H6.5V6.5H10.5Z', 'red', 'M10.5 4.5L15 8H6.5V6.5H10.5Z'))

# ---------------------------------------------------------------------------
# Wizard: what to do

svg('rhyme', [outline('M9.5 11V1.5C9.5 4 13.5 4.5 13.5 8')] + circle(7, 11.5, 2.5, 'purple'))

# Two sparkles: generative writing.
svg('generate', shape('M6 2C6.5 5.5 7.5 7 11.5 7.5V8.5C7.5 9 6.5 10.5 6 14C5.5 10.5 4.5 9 0.5 8.5V7.5C4.5 7 5.5 5.5 6 2Z',
                      'purple', 'M6 2C6.5 5.5 7.5 7 11.5 7.5V8H0.5V7.5C4.5 7 5.5 5.5 6 2Z')
    + shape('M12.5 0.5C12.8 2.2 13.3 2.7 15 3V3.5C13.3 3.8 12.8 4.3 12.5 6C12.2 4.3 11.7 3.8 10 3.5V3C11.7 2.7 12.2 2.2 12.5 0.5Z', 'yellow'))

# A speech bubble with a spark: artificial intelligence.
svg('ai', shape('M2.5 2.5H13.5A1 1 0 0 1 14.5 3.5V10.5A1 1 0 0 1 13.5 11.5H7.5L4.5 14.5V11.5H2.5A1 1 0 0 1 1.5 10.5V3.5A1 1 0 0 1 2.5 2.5Z',
                'cyan', 'M2.5 2.5H13.5L1.5 9V3.5A1 1 0 0 1 2.5 2.5Z')
    + shape('M8 4C8.3 5.8 8.7 6.2 10.5 6.5V7.5C8.7 7.8 8.3 8.2 8 10C7.7 8.2 7.3 7.8 5.5 7.5V6.5C7.3 6.2 7.7 5.8 8 4Z', 'yellow'))

# Three sliders: preferences.
svg('preferences', [outline('M1.5 3.5H14.5'), outline('M1.5 8H14.5'), outline('M1.5 12.5H14.5')]
    + circle(10.5, 3.5, 2, 'purple', highlight=False) + circle(5.5, 8, 2, 'cyan', highlight=False)
    + circle(9.5, 12.5, 2, 'yellow', highlight=False))

# A die showing five: generate more, at random.
svg('more', box(1.5, 1.5, 14.5, 14.5, 'grey', r=2)
    + [f'<path fill="{INK}" d="M4 4H6V6H4ZM10 4H12V6H10ZM7 7H9V9H7ZM4 10H6V12H4ZM10 10H12V12H10Z"/>'])

# A check mark: spelling, as in "spell check".
svg('spelling', shape('M1.5 8.5L4.5 5.5L6.5 7.5L11.5 2.5L14.5 5.5L6.5 13.5Z', 'green', 'M1.5 8.5L4.5 5.5L6.5 7.5L11.5 2.5L13 4L6.5 10.5Z'))

svg('find', shape('M7.5 3.5C5.5 2 3.5 2 1.5 2.5V12.5C3.5 12 5.5 12 7.5 13.5Z', 'cyan', 'M7.5 3.5C5.5 2 3.5 2 1.5 2.5V10Z')
    + shape('M7.5 3.5C9.5 2 11.5 2 13.5 2.5V12.5C11.5 12 9.5 12 7.5 13.5Z', 'cyan'))

svg('start-like', shape('M1.5 5.5H4.5L8.5 2V14L4.5 10.5H1.5Z', 'yellow', 'M1.5 5.5H4.5L8.5 2V8H1.5Z')
    + [outline('M11 5.5A3.5 3.5 0 0 1 11 10.5'), outline('M13 3.5A6.5 6.5 0 0 1 13 12.5')])

# ---------------------------------------------------------------------------
# Wizard: which line

svg('previous-line', [outline('M1.5 4.5H7.5'), outline('M1.5 8.5H7.5'), outline('M1.5 12.5H7.5')]
    + shape('M12.5 2.5L15.5 6.5H13.5V13.5H11.5V6.5H9.5Z', 'cyan'))
svg('next-line', [outline('M1.5 3.5H7.5'), outline('M1.5 7.5H7.5'), outline('M1.5 11.5H7.5')]
    + shape('M12.5 13.5L15.5 9.5H13.5V2.5H11.5V9.5H9.5Z', 'cyan'))
svg('specific-line', [outline('M1.5 1.5H10.5'), outline('M1.5 13.5H10.5')]
    + box(1.5, 4.5, 14.5, 10.5, 'yellow', highlight=False) + [outline('M3.5 7.5H11.5')])
svg('pattern', box(1.5, 1.5, 6.5, 6.5, 'purple') + box(9.5, 1.5, 14.5, 6.5, 'cyan')
    + box(1.5, 9.5, 6.5, 14.5, 'purple') + box(9.5, 9.5, 14.5, 14.5, 'cyan'))

# ---------------------------------------------------------------------------
# Wizard: how words relate

svg('means', box(2.5, 1.5, 13.5, 14.5, 'red') + [outline('M4.5 1.5V14.5')]
    + shape('M8.5 1.5V7.5L10 6L11.5 7.5V1.5Z', 'yellow'))

svg('same-meaning', shape('M2.5 2.5H13.5A1 1 0 0 1 14.5 3.5V10.5A1 1 0 0 1 13.5 11.5H7L4.5 14V11.5H2.5A1 1 0 0 1 1.5 10.5V3.5A1 1 0 0 1 2.5 2.5Z',
                          'green', 'M2.5 2.5H13.5L1.5 10V3.5A1 1 0 0 1 2.5 2.5Z')
    + [outline('M5.5 5.5H10.5'), outline('M5.5 8.5H10.5')])

svg('opposite', [outline('M5.5 4.5H14.5'), outline('M1.5 11.5H10.5')]
    + shape('M1.5 4.5L5.5 1.5V7.5Z', 'red') + shape('M14.5 11.5L10.5 8.5V14.5Z', 'cyan'))


def tree(top, low):
    return ([outline('M7.5 5.5V8.5'), outline('M3.5 10.5V8.5H11.5V10.5')]
            + box(5.5, 1.5, 9.5, 5.5, top, highlight=False)
            + box(1.5, 10.5, 5.5, 14.5, low, highlight=False) + box(9.5, 10.5, 13.5, 14.5, low, highlight=False))


svg('kinds', tree('grey', 'yellow'))
svg('broader', tree('yellow', 'grey'))

svg('parts', shape('M2.5 4.5H5.5A2 2 0 1 1 9.5 4.5H12.5V7.5A2 2 0 1 1 12.5 11.5V14.5H2.5Z', 'green',
                   'M2.5 4.5H5.5A2 2 0 1 1 9.5 4.5H11.5L2.5 13.5Z'))

svg('contains', circle(8, 4.5, 3, 'purple', highlight=False)
    + box(1.5, 7.5, 14.5, 14.5, 'orange') + [outline('M5.5 10.5H10.5')])

# Two overlapping rings: things that go together.
svg('associated', circle(5.5, 8, 4, 'grey') + circle(10.5, 8, 4, 'cyan')
    + [outline('M5.5 4A4 4 0 0 1 5.5 12')])

svg('any-word', shape('M8 1C8.5 5 10.5 7 14.5 7.5V8.5C10.5 9 8.5 11 8 15C7.5 11 5.5 9 1.5 8.5V7.5C5.5 7 7.5 5 8 1Z',
                      'yellow', 'M8 1C8.5 5 10.5 7 14.5 7.5V8H1.5V7.5C5.5 7 7.5 5 8 1Z'))

# ---------------------------------------------------------------------------
# Wizard: how words sound

svg('sounds-same', shape('M2.5 1.5H8.5A1 1 0 0 1 9.5 2.5V6.5A1 1 0 0 1 8.5 7.5H5L3 9.5V7.5H2.5A1 1 0 0 1 1.5 6.5V2.5A1 1 0 0 1 2.5 1.5Z', 'cyan')
    + shape('M7.5 6.5H13.5A1 1 0 0 1 14.5 7.5V11.5A1 1 0 0 1 13.5 12.5H13V14.5L11 12.5H7.5A1 1 0 0 1 6.5 11.5V7.5A1 1 0 0 1 7.5 6.5Z', 'cyan'))

svg('sounds-like', shape('M3.5 6.5A4.5 4.5 0 0 1 12.5 6.5C12.5 9 10.5 9.5 10 11.5A2.5 2.5 0 0 1 5.5 13', 'red',
                         'M3.5 6.5A4.5 4.5 0 0 1 11.5 3.5L4.5 10.5C3.9 9.4 3.5 8 3.5 6.5Z')
    + [outline('M6.5 6.5A1.5 1.5 0 0 1 9.5 6.5C9.5 7.5 8.5 8 8 8.5')])

svg('search', circle(6.5, 6.5, 4.5, 'grey') + [outline('M10 10L14.5 14.5')])

# ---------------------------------------------------------------------------
# Wizard: editing, for a right-click

# Scissors: two rings, two crossing blades.
svg('cut', [outline('M5.5 10L11.5 1.5'), outline('M10.5 10L4.5 1.5')]
    + circle(4.5, 12, 2.5, 'red', highlight=False) + circle(11.5, 12, 2.5, 'red', highlight=False))
# Two sheets, one over the other.
svg('copy', box(1.5, 1.5, 10.5, 10.5, 'grey', highlight=False) + box(5.5, 5.5, 14.5, 14.5, 'cyan'))
# A clipboard with its clip.
svg('paste', box(2.5, 2.5, 13.5, 14.5, 'orange') + box(5.5, 1.5, 10.5, 4.5, 'grey', highlight=False)
    + [outline('M5.5 8.5H10.5'), outline('M5.5 11.5H8.5')])
# Lines in a dashed frame: everything selected.
svg('select-all', [f'<path d="M1.5 1.5H14.5V14.5H1.5Z" stroke="{INK}" stroke-width="1" stroke-dasharray="2 1.5"/>']
    + box(3.5, 3.5, 12.5, 12.5, 'cyan', highlight=False) + [outline('M5.5 6.5H10.5'), outline('M5.5 9.5H9.5')])
# Curved arrows, back and forward.
svg('undo', [outline('M3.5 6.5H10A3.5 3.5 0 0 1 10 13.5H6.5')] + shape('M1.5 6.5L5.5 3V10Z', 'purple'))
svg('redo', [outline('M12.5 6.5H6A3.5 3.5 0 0 0 6 13.5H9.5')] + shape('M14.5 6.5L10.5 3V10Z', 'purple'))

# ---------------------------------------------------------------------------
# Wizard: more word tools

# Stress marks over a line: x / x /, for fitting the rhythm.
svg('rhythm', [outline('M1.5 13.5H14.5')]
    + box(1.5, 8.5, 3.5, 11.5, 'grey', r=0.5, highlight=False) + box(5.5, 3.5, 7.5, 11.5, 'purple', r=0.5, highlight=False)
    + box(9.5, 8.5, 11.5, 11.5, 'grey', r=0.5, highlight=False) + box(12.5, 3.5, 14.5, 11.5, 'purple', r=0.5, highlight=False))
# One word, three branches: its other forms.
svg('forms', box(1.5, 5.5, 6.5, 10.5, 'yellow') + [outline('M6.5 8H9.5'), outline('M9.5 3.5V12.5'),
                                                   outline('M9.5 3.5H11'), outline('M9.5 8H11'), outline('M9.5 12.5H11')]
    + circle(13, 3.5, 1.5, 'cyan', highlight=False) + circle(13, 8, 1.5, 'cyan', highlight=False)
    + circle(13, 12.5, 1.5, 'cyan', highlight=False))
# Letter tiles, one turned: wordplay.
svg('play', box(1.5, 5.5, 7.5, 11.5, 'yellow') + [outline('M3.5 9.5L4.5 7.5L5.5 9.5')]
    + [f'<g transform="rotate(12 11.5 7.5)">'] + box(8.5, 4.5, 14.5, 10.5, 'orange') + [outline('M10.5 6.5V8.5H12.5'), '</g>'])

# ---------------------------------------------------------------------------
# Wizard: AI

# A page under a magnifying glass: analyse the poem.
svg('analyse', page(['M4.5 5.5H8.5', 'M4.5 8.5H6.5']) + circle(10.5, 10.5, 3, 'cyan') + [outline('M12.5 12.5L15 15')])
# A page with a note at its top: explain the poem.
svg('explain', page(['M4.5 9.5H10.5', 'M4.5 11.5H8.5']) + box(3.5, 3.5, 9.5, 6.5, 'purple', r=0.5, highlight=False))
# A ruler: how long.
svg('length', box(1.5, 5.5, 14.5, 10.5, 'yellow') + [outline('M4.5 5.5V7.5'), outline('M7.5 5.5V8.5'),
                                                     outline('M10.5 5.5V7.5'), outline('M13 5.5V8.5')])
