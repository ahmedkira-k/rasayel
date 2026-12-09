"""Write rasayel.ico from the same drawing the tray uses."""
from rasayel.app.tray import _icon_image

_icon_image().save("rasayel.ico", sizes=[(16, 16), (32, 32), (48, 48), (64, 64)])
