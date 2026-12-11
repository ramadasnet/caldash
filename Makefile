APP_ID := net.ramadas.caldash
# Apple development team for signing. Defaults to the team of the first Apple Development
# certificate in the keychain; override with `make ios-run IOS_TEAM=ABCDE12345`.
IOS_TEAM ?= $(shell security find-certificate -c "Apple Development" -p 2>/dev/null | openssl x509 -noout -subject 2>/dev/null | sed -n 's/.*OU=\([A-Z0-9]*\).*/\1/p')
# UDID of the iPad, detected from the first connected physical iPad when empty.
IOS_DEVICE ?=

.PHONY: android-run ios-run

# Build, install and start the debug app on the connected Android tablet.
android-run:
	cd android && ./gradlew installDebug
	adb shell monkey -p $(APP_ID) -c android.intent.category.LAUNCHER 1 > /dev/null

# Build, install and start the debug app on the connected iPad.
ios-run:
	@device="$(IOS_DEVICE)"; \
	if [ -z "$$device" ]; then \
		device=$$(xcrun devicectl list devices | awk '/iPad/ && /physical/ && /available/ { for (i = 1; i <= NF; i++) if ($$i ~ /^[0-9A-F]+-[0-9A-F]+$$/) { print $$i; exit } }'); \
	fi; \
	if [ -z "$$device" ]; then echo "No connected iPad found"; exit 1; fi; \
	set -e; \
	cd ios && xcodegen generate; \
	xcodebuild -project Caldash.xcodeproj -scheme Caldash -configuration Debug \
		-destination "id=$$device" -derivedDataPath build -allowProvisioningUpdates \
		$(if $(IOS_TEAM),DEVELOPMENT_TEAM=$(IOS_TEAM)) build; \
	xcrun devicectl device install app --device "$$device" build/Build/Products/Debug-iphoneos/Caldash.app; \
	xcrun devicectl device process launch --device "$$device" $(APP_ID)
