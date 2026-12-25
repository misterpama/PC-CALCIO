"""Restore existing Manager illustrations without replacing their content."""

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageOps

from preview_manager_arrival import camera_art
from preview_manager_hub import ART, atlas_cell, pitch_art, transfer_arrow
from preview_manager_purchase import safe_icon


def enhance(image, *, saturation, contrast=1.04, sharpness=48):
    image = ImageEnhance.Color(image).enhance(saturation)
    image = ImageEnhance.Contrast(image).enhance(contrast)
    return image.filter(ImageFilter.UnsharpMask(radius=1, percent=sharpness, threshold=3))


def color_market_portrait(source, face, feather):
    gray = source.convert("L")
    neutral = ImageOps.colorize(gray, "#151b25", "#dce6ec")
    warm = ImageOps.colorize(gray, "#261c21", "#f4c9a0")
    mask = Image.new("L", source.size)
    ImageDraw.Draw(mask).polygon(face, fill=226)
    return Image.composite(warm, neutral, mask.filter(ImageFilter.GaussianBlur(feather)))


def color_transfer_scene(source):
    return color_market_portrait(source, ((56, 169), (77, 139), (110, 120), (151, 118),
                                          (194, 107), (227, 119), (238, 153), (232, 194),
                                          (215, 231), (190, 264), (159, 284), (128, 285),
                                          (103, 260), (80, 236), (65, 204)), feather=7)


def finish_market_portrait(image):
    return enhance(image, saturation=1.21)


def tile(atlas, role, size):
    index, center, _ = ART[role]
    density = 2
    if index is None:
        return enhance(pitch_art(size, role == "avversari", density=density),
                       saturation=1.18, contrast=1.08, sharpness=0)
    source = atlas_cell(atlas, role)
    # The source already has a pixel texture. Remove fine stipple before reduction,
    # then sharpen at the output density; sharpening the atlas would amplify the stipple.
    source = source.filter(ImageFilter.GaussianBlur(radius=1.8))
    market = role in ("comprare", "vendere")
    if market:
        source = color_transfer_scene(source)
    if role == "vendere":
        source = ImageOps.mirror(source)
    image = ImageOps.fit(source, tuple(density * value for value in size),
                         method=Image.Resampling.LANCZOS, centering=center)
    image = finish_market_portrait(image) if market else enhance(image, saturation=1.15)
    if market:
        transfer_arrow(image, role, size, density=density)
    return image


def bonus_portrait(source, size):
    working_size = tuple(4 * value for value in size)
    image = ImageOps.fit(source.convert("RGB"), working_size, Image.Resampling.LANCZOS)
    # The tint follows the face and neck in the existing crop, leaving hair and jersey cool.
    face = ((.21, .37), (.26, .36), (.33, .28), (.46, .26), (.59, .23),
            (.69, .22), (.74, .30), (.78, .40), (.77, .48), (.71, .57),
            (.75, .67), (.75, .72), (.68, .78), (.57, .82), (.48, .81),
            (.36, .77), (.29, .71), (.29, .64), (.30, .54), (.26, .49), (.22, .46))
    face = tuple((x * image.width, y * image.height) for x, y in face)
    toned = color_market_portrait(image, face, feather=image.width * .023)
    image = toned.resize(tuple(2 * value for value in size), Image.Resampling.LANCZOS)
    return finish_market_portrait(image)


def recolor_vector(scene, draw, colors, *args):
    start = len(scene.elements)
    draw(scene, *args)
    for index in range(start, len(scene.elements)):
        fragment = scene.elements[index]
        for old, new in colors.items():
            fragment = fragment.replace(f'"{old}"', f'"{new}"')
        scene.elements[index] = fragment


def broadcast_camera(scene):
    recolor_vector(scene, camera_art, {
        "#44474a": "#384a5a", "#26282a": "#20303d", "#b4b6b5": "#c8d4d9",
        "#232529": "#182532", "#515456": "#536978", "#cccecb": "#dfebed",
        "#727779": "#6e858f", "#252729": "#263944", "#bfc2bd": "#c0d6d9",
        "#303538": "#263f51", "#c6c8c3": "#cddfe1", "#112d3b": "#0c344b",
        "#40799a": "#53a2c7", "#333638": "#2b3e4d",
    })


def market_safe(scene, x, y):
    recolor_vector(scene, safe_icon, {
        "#737775": "#626f7c", "#b6b9b6": "#a4b5c2", "#747876": "#596b79",
        "#f1f1ed": "#edf3f5", "#727976": "#536575", "#c4c6c1": "#bccbd3",
        "#e9e9e3": "#e4eff2", "#dde0da": "#d2e1e7", "#858a86": "#8599a6",
        "#5d6663": "#485b69", "#f0efea": "#f1f5f4", "#838b87": "#617687",
        "#ecebe4": "#e5eced", "#b4b8b2": "#aebec5", "#656d68": "#536878",
        "#f0f1eb": "#f5f4e9", "#737e77": "#546c7c", "#e5e6df": "#e9efef",
        "#909790": "#8398a3", "#ebebe5": "#e7edee", "#535d56": "#415667",
    }, x, y)
