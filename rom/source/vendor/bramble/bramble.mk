PRODUCT_PACKAGES += Bramble
PRODUCT_PACKAGES += BrambleWallpapers
PRODUCT_PACKAGES += BrambleLook BrambleLookSystemUI
PRODUCT_PACKAGES += BrambleWorld
PRODUCT_PACKAGES += BrambleMessenger
PRODUCT_PACKAGES += BrambleMail
# A test app. Take this line out to leave it out.
PRODUCT_PACKAGES += BrambleOpenRcs
PRODUCT_PACKAGES += BrambleMicroG BrambleMicroGCompanion
PRODUCT_PACKAGES += bramble-keep-recovery
$(call inherit-product, vendor/bramble/icons/icons.mk)
$(call inherit-product, vendor/bramble/sounds/sounds.mk)
PRODUCT_PACKAGES += bramble-root
# Until setup or the SIM says otherwise. Without one Android starts on the first in its list, in the middle of the Pacific.
PRODUCT_PRODUCT_PROPERTIES += persist.sys.timezone=America/Halifax
