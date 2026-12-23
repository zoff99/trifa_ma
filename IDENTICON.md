# The default avatar (identicon)

A friend without an own avatar picture gets a generated one: 5 x 5 colored
dots, made from the friend's Tox public key.

![Example](images/identicon/identicon_example.png)

- The same public key always gives the same picture.
- Different keys nearly always look different, so it helps to notice a wrong
  key. It is no proof: similar pictures are possible, only the full key is
  unique.
- Nothing is random and nothing is sent. Everybody can calculate it.

This page explains every step, so that you can write it in any programming
language. The algorithm is the
[ToxIdenticon](https://github.com/Tox/Tox-Client-Standard/blob/master/appendix/ToxIdenticons.md)
of the Tox Client Standard, so other Tox clients that follow it show the same
picture.

## The idea in 5 lines

1. Hash the public key with SHA-256. This gives 32 bytes.
2. The last 6 bytes choose a dark color.
3. The 6 bytes before them choose a light color.
4. The first 15 bytes choose for each dot: dark or light.
5. Draw the dots. The right side is the mirror image of the left side.

```text
hash byte:  0 ............. 14 | 15 ... 19 | 20 ...... 25 | 26 ..... 31
used for:   dots               | not used  | light color  | dark color
```

All positions on this page start to count at 0.

## The example

We use the public key of Echobot in every step. Compare your own numbers with
these numbers after each step.

```text
76518406F6A9F2217E8DC487CC783C25CC16A15EB36FF32E335A235342C48A39
```

## Step 1: get the 32 bytes of the public key

The public key is 64 hex characters. 2 hex characters are 1 byte, so this gives
32 bytes: `0x76`, `0x51`, `0x84` ... `0x39`.

If you have a full Tox ID (76 hex characters), use only the first 64.

## Step 2: hash the bytes

```text
hash = SHA256(the 32 bytes)
```

Example:

```text
ecac3754ece2a229dc40f0adff6e3041b8ce4a44c8ec3bd778f90dfd3529e5b7
```

Hash the 32 **bytes**, not the text with the 64 characters.

## Step 3: calculate the 2 colors

Do this 2 times:

| | hash bytes | lightness | saturation |
|---|---|---|---|
| dark color | 26 to 31 | 0.3 | 0.5 |
| light color | 20 to 25 | 0.8 | 0.5 |

**3a. Read the 6 bytes as 1 big number.** The first byte is the most
significant one, the same way you read a normal number:

```text
number = 0
for each of the 6 bytes:
    number = number * 256 + byte
```

The number needs 48 bits. Use a 64 bit integer.

**3b. Calculate the hue.** The hue says which color it is on the color wheel
(red, yellow, green, blue ...). Scale the number to 0.0 ... 1.0:

```text
hue = number / 281474976710655.0
```

`281474976710655` is `0xFFFFFFFFFFFF`, the biggest number with 6 bytes. This
must be a division with decimal places.

**3c. Convert hue, saturation and lightness (HSL) to red, green and blue.**

```text
if lightness < 0.5:
    high = lightness * (1 + saturation)
else:
    high = lightness + saturation - lightness * saturation
low = 2 * lightness - high

red   = part(hue + 1/3)
green = part(hue)
blue  = part(hue - 1/3)

part(p):
    if p < 0: p = p + 1
    if p > 1: p = p - 1
    if p < 1/6: return low + (high - low) * 6 * p
    if p < 1/2: return high
    if p < 2/3: return low + (high - low) * (2/3 - p) * 6
    return low
```

Then multiply each part by 255 and cut off the decimal places (do not round):
`114.75` becomes `114`.

Example:

| | hash bytes | number | hue | red, green, blue |
|---|---|---|---|---|
| dark color | `0dfd3529e5b7` | 15381169825207 | 0.054645 | 114, 63, 38 |
| light color | `c8ec3bd778f9` | 220916941814009 | 0.784855 | 214, 178, 229 |

A difference of 1 in a color value is fine. It comes from the precision of the
decimal numbers, and nobody can see it.

## Step 4: choose the color of each dot

1 hash byte decides about 1 dot:

- **even** number: dark color
- **odd** number: light color

The hash bytes 0 to 14 fill 5 rows with 3 bytes each. The first byte of a row
is for the **center** column, the second byte for the 2 columns next to it, the
third byte for the 2 outer columns:

```text
column:              0  1  2  3  4
distance to center:  2  1  0  1  2

distance = abs(column - 2)
position = row * 3 + distance
light    = (hash[position] % 2) == 1
```

This gives these positions in the hash:

```text
        column 0   1   2   3   4
row 0          2   1   0   1   2
row 1          5   4   3   4   5
row 2          8   7   6   7   8
row 3         11  10   9  10  11
row 4         14  13  12  13  14
```

Example, `#` is a light dot and `.` is a dark dot:

```text
       hash bytes       even or odd        dots
row 0  0xec 0xac 0x37   even even odd    #  .  .  .  #
row 1  0x54 0xec 0xe2   even even even   .  .  .  .  .
row 2  0xa2 0x29 0xdc   even odd  even   .  #  .  #  .
row 3  0x40 0xf0 0xad   even even odd    #  .  .  .  #
row 4  0xff 0x6e 0x30   odd  even even   .  .  #  .  .
```

## Step 5: draw the picture

1. Fill the whole picture with the dark color.
2. Draw a square in the light color for each light dot.

The size is up to you. TRIfAma uses:

- picture: 275 x 275 pixels
- 1 dot: 40 x 40 pixels, without gaps
- border: 37 pixels on the left and on the top

```text
left = 37 + column * 40
top  = 37 + row * 40
```

The border is there because TRIfAma shows avatars as a circle. Without it the
circle would cut off much more of the dots in the corners.

## Complete program

This Python program needs no extra modules. It writes the picture to
`identicon.ppm`, most image viewers can open it.

```python
import hashlib

PUBLIC_KEY = "76518406F6A9F2217E8DC487CC783C25CC16A15EB36FF32E335A235342C48A39"

IMAGE_SIZE = 275
DOT_SIZE = 40
BORDER = 37


def part(low, high, p):
    if p < 0:
        p = p + 1
    if p > 1:
        p = p - 1
    if p < 1 / 6:
        return low + (high - low) * 6 * p
    if p < 1 / 2:
        return high
    if p < 2 / 3:
        return low + (high - low) * (2 / 3 - p) * 6
    return low


def hsl_to_rgb(hue, saturation, lightness):
    if lightness < 0.5:
        high = lightness * (1 + saturation)
    else:
        high = lightness + saturation - lightness * saturation
    low = 2 * lightness - high
    red = part(low, high, hue + 1 / 3)
    green = part(low, high, hue)
    blue = part(low, high, hue - 1 / 3)
    return int(red * 255), int(green * 255), int(blue * 255)


def color_from_hash(hash_bytes, first_byte, lightness):
    number = 0
    for i in range(6):
        number = number * 256 + hash_bytes[first_byte + i]
    hue = number / 281474976710655.0
    return hsl_to_rgb(hue, 0.5, lightness)


def is_light_dot(hash_bytes, row, column):
    distance = abs(column - 2)
    position = row * 3 + distance
    return hash_bytes[position] % 2 == 1


# steps 1 and 2
hash_bytes = hashlib.sha256(bytes.fromhex(PUBLIC_KEY)).digest()
# step 3
dark = color_from_hash(hash_bytes, 26, 0.3)
light = color_from_hash(hash_bytes, 20, 0.8)
print("hash ", hash_bytes.hex())
print("dark ", dark)
print("light", light)

# step 4
for row in range(5):
    line = ""
    for column in range(5):
        if is_light_dot(hash_bytes, row, column):
            line = line + "# "
        else:
            line = line + ". "
    print(line)

# step 5
with open("identicon.ppm", "wb") as f:
    f.write(b"P6 %d %d 255\n" % (IMAGE_SIZE, IMAGE_SIZE))
    for y in range(IMAGE_SIZE):
        for x in range(IMAGE_SIZE):
            column = (x - BORDER) // DOT_SIZE
            row = (y - BORDER) // DOT_SIZE
            color = dark
            if 0 <= column < 5 and 0 <= row < 5:
                if is_light_dot(hash_bytes, row, column):
                    color = light
            f.write(bytes(color))
```

## More keys to test your code

| public key | dark color | light color |
|---|---|---|
| A: 64 times `0` | 38, 114, 45 | 178, 229, 209 |
| B: `000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F` | 62, 38, 114 | 178, 229, 214 |
| C: 64 times `F` | 114, 38, 92 | 184, 229, 178 |

```text
A                  B                  C
.  .  .  .  .      #  #  #  #  #      #  .  #  .  #
.  .  #  .  .      .  .  #  .  .      .  #  .  #  .
.  #  #  #  .      #  .  #  .  #      #  #  #  #  #
#  #  #  #  #      .  .  .  .  .      .  .  .  .  .
.  #  .  #  .      #  .  #  .  #      #  #  .  #  #
```

## Common mistakes

- **All colors and dots are wrong:** You hashed the hex text and not the
  bytes, or you used the full Tox ID and not only the public key.
- **The dots are right, the colors are wrong:** The 6 bytes were read in the
  wrong order, or the division cut off the decimal places and the hue is
  always 0.
- **Wrong colors in Java or C:** A byte can be negative there (-128 to 127).
  Use `byte & 0xFF`.
- **Wrong colors in JavaScript:** Bit shifts only work with 32 bits there. Use
  `number * 256 + byte` as in step 3a.
- **The picture is not symmetric, or it looks turned inside out:** The first
  byte of a row is for the center column and not for the left column.
- **Dark and light are swapped:** An even byte is dark, an odd byte is light.

## In the TRIfAma source code

- `Identicon.java` has the whole algorithm. `create_bitmap()` creates the
  picture from the public key.
- `AvatarHelper.create_avatar_identicon_for_pubkey()` saves the picture as the
  avatar of the friend. After that it is handled like any other avatar.

The letters in colored circles in conferences and groups are something else.
They do not use this algorithm.
