from PIL import Image, ImageDraw

# 18x18 mob effect icon: bright cyan lightning bolt with a light core and dark rim.
size = 18
img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
draw = ImageDraw.Draw(img)

bolt = [(11, 1), (4, 10), (8, 10), (6, 17), (14, 7), (10, 7)]
draw.polygon(bolt, fill=(24, 52, 92, 255))
inner = [(11, 3), (6, 9), (9, 9), (7, 14), (12, 8), (9, 8)]
draw.polygon(inner, fill=(104, 208, 255, 255))
core = [(10, 4), (7, 9), (9, 9), (8, 12), (11, 8), (9, 8)]
draw.polygon(core, fill=(214, 246, 255, 255))

img.save(r"C:\Users\xiaoye\Desktop\mc mode\src\main\resources\assets\doraemon_gadgets\textures\mob_effect\shock.png")
print("written")
