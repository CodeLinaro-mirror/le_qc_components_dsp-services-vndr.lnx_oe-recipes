DESCRIPTION       = "Fastrpc devicetree"
LICENSE           = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://Makefile;md5=febcda0bf58d4266ffa5a125675c3fc3"

inherit linux-kernel-base deploy

FILESPATH   =+ "${WORKSPACE}:"
SRC_URI     =  "file://vendor/qcom/opensource/dsp-devicetree"

S = "${UNPACKDIR}/vendor/qcom/opensource/dsp-devicetree"

do_configure[depends] = "virtual/kernel:do_shared_workdir"

KERNEL_VERSION = "${@get_kernelversion_headers('${STAGING_KERNEL_BUILDDIR}')}"
KERNEL_KIT = "${@'${KERNEL_PREBUILT_PATH}' if d.getVar('MACHINE_USES_KERNEL_PREBUILTS') == 'True' else '${STAGING_KERNEL_BUILDDIR}'}"

EXTRA_OEMAKE += "TARGET_SUPPORT=${BASEMACHINE}"

ENABLED_TARGET_PLATFORMS = "pebble-le kalama-le"

DEPENDS = " virtual/kernel rsync-native coreutils-native"

# Disable parallel make
PARALLEL_MAKE = ""

# Disable parallel make
PARALLEL_MAKE = "-j1"

do_compile[lockfiles] = "${TMPDIR}/build_modules.lock"

do_configure () {
	:
}

EXT_MODULES = "${@os.path.relpath("${S}", "${KERNEL_PLATFORM_PATH}")}"

do_compile() {
    cd ${KERNEL_PLATFORM_PATH}
    BUILD_CONFIG=${KERNEL_BUILD_CONFIG} \
    KBUILD_OPTIONS="ARCH=arm64" \
    EXT_MODULES=${EXT_MODULES} \
    ROOTDIR=${WORKSPACE}/ \
    MODULE_OUT=${S} \
    KERNEL_KIT=${KERNEL_KIT}/ \
    OUT_DIR=temp_out_dir \
    ./build/build_module.sh dtbs
}

do_deploy() {
    if [ "${@ '1' if d.getVar('TARGET_BOARD_PLATFORM') in d.getVar('ENABLED_TARGET_PLATFORMS').split() else '0'}" = "1" ]; then
        install -d ${DEPLOYDIR}/tech_dtbs
        cp -a \
        ${S}/${MACHINE}/*.dtbo \
        ${DEPLOYDIR}/tech_dtbs/
    else
        install -d ${DEPLOYDIR}/build-artifacts/techpack-dtbos
        cp -a \
        ${S}/${VM_KERNEL_TARGET}/*.dtbo \
        ${DEPLOYDIR}/build-artifacts/techpack-dtbos/
    fi
}

addtask do_deploy after do_install

FILES:${PN} += "${sysconfdir}/*"
ALLOW_EMPTY:${PN} = "1"