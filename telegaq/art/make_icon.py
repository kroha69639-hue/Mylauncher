from PIL import Image, ImageDraw, ImageFont
import sys, glob
S = 1024
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
grad = Image.new("RGBA", (S, S))
gd = ImageDraw.Draw(grad)
for y in range(S):
    for_x = None
for y in range(S):
    t = y / S
    gd.line([(0, y), (S, y)], fill=(int(124 - 60*t), int(92 + 60*t), int(246 - 20*t), 255))
mask = Image.new("L", (S, S), 0)
ImageDraw.Draw(mask).rounded_rectangle([0, 0, S-1, S-1], 240, fill=255)
img.paste(grad, (0, 0), mask)
d = ImageDraw.Draw(img)
W = (255, 255, 255, 255)
# облачко сообщения
d.rounded_rectangle([190, 220, 834, 700], 170, fill=W)
d.polygon([(300, 640), (260, 830), (460, 690)], fill=W)
fonts = glob.glob("/usr/share/fonts/**/DejaVuSans-Bold.ttf", recursive=True)
f = ImageFont.truetype(fonts[0], 400)
d.text((512, 440), "q", font=f, fill=(104, 112, 240, 255), anchor="mm")
img.save(sys.argv[1] + "/logo.png")
for size, folder in [(192, "mipmap-xxxhdpi"), (144, "mipmap-xxhdpi")]:
    img.resize((size, size), Image.LANCZOS).save(f"{sys.argv[2]}/{folder}/ic_launcher.png")
