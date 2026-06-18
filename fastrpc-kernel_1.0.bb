#********************************************************************************#
# This BitBake recipe is added as an additional build path for the Tech module,  #
# enabling compilation through the Makefile/Kbuild workflow.                     #
#                                                                                #
# It is fully independent of the Bazel build system and is intended only for     #
# Makefile/Kbuild-based builds. Existing Bazel builds remain unchanged and are   #
# not affected by this recipe.                                                   #
#********************************************************************************#
DESCRIPTION = "Fastrpc Kernel drivers built via Kbuild/Makefile instead of Bazel"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://${COREBASE}/meta/files/common-licenses/${LICENSE};md5=801f80980d171dd6425610833a22dbe6"

SUMMARY = "adsprpc-kernel libraries"

inherit autotools linux-kernel-base deploy module

PR = "r0"

COMPATIBLE_MACHINE = "pebble"

DEPENDS = "rsync-native"
DEPENDS += "bc-native bison-native virtual/kernel-toolchain-native linux-msm-headers"

do_configure[depends] += "virtual/kernel:do_shared_workdir"

FILESPATH   =+ "${WORKSPACE}:"
SRC_URI     =  "file://vendor/qcom/opensource/dsp-kernel/"

S = "${WORKDIR}/vendor/qcom/opensource/dsp-kernel"
B = "${S}"

ENABLED_TARGET_PLATFORMS = "pebble-le"
PROVIDES = "kernel-module-fastrpc-kernel"

# Disable parallel make
PARALLEL_MAKE = "-j1"

STRIP_VERSION = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', '${KP_STRIP_VERSION}', '9.3.0', d)}"
SIGN_PATH = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', 'dist', '../msm-kernel/scripts', d)}"
CERT_PATH = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', 'dist', '../msm-kernel/certs', d)}"
LD_PATH = "${@oe.utils.conditional('KERNEL_TOOLS_USES_MUSLC', 'True', "${LD_PATH_MUSLC}", "${LD_PATH_GLIBC}", d)}"
GCCVER_AVAILABLE := "${@''.join(filter(lambda x: x != '%', '${GCCVERSION}'))}.0"
STRIP_VERSION = "${GCCVER_AVAILABLE}"

# ============ Build parameters ============
EXTRA_OEMAKE:append = " M=${S}"
EXTRA_OEMAKE:append = " TARGET_SUPPORT=${BASEMACHINE}"
EXTRA_OEMAKE:append = " KCPPFLAGS='-I${STAGING_INCDIR} -I${STAGING_INCDIR}/soc-repo -I${STAGING_INCDIR}/soc-repo/uapi'"

# ============ Toolchain configuration ============
KERNEL_CC = "${STAGING_BINDIR_NATIVE}/clang/bin/clang \
             -target ${TARGET_ARCH}${TARGET_VENDOR}-${TARGET_OS}"
KERNEL_LD = "${STAGING_BINDIR_NATIVE}/clang/bin/ld.lld"
KERNEL_AR = "${STAGING_BINDIR_NATIVE}/clang/bin/llvm-ar"
KERNEL_OBJCOPY = "${STAGING_BINDIR_NATIVE}/clang/bin/llvm-objcopy"
KERNEL_STRIP = "${STAGING_BINDIR_NATIVE}/clang/bin/llvm-strip"
KERNEL_VERSION = "${@get_kernelversion_file("${STAGING_KERNEL_BUILDDIR}")}"
MAKE_TARGETS = "modules"

SOCINCLUDE = "-I${STAGING_INCDIR}/soc-repo"
EXTRA_OEMAKE:append = " SOCINCLUDE='${SOCINCLUDE}'"

do_configure() {
  cp -f ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Makefile.am ${B}/Makefile
  cp -f ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Kbuild.am ${B}/Kbuild
}

do_strip_and_sign_modules() {
   install -m 0755 ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-trusted-adsprpc.ko -D ${WORKDIR}/frpc-trusted-adsprpc.ko
  # strip debug symbols and sign the module
  ${STAGING_DIR_NATIVE}/usr/libexec/aarch64-oe-linux/gcc/aarch64-oe-linux/${STRIP_VERSION}/strip \
        --strip-debug ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-trusted-adsprpc.ko
  LD_LIBRARY_PATH=${LD_PATH} \
  ${KERNEL_PREBUILT_PATH}/${SIGN_PATH}/sign-file sha1 ${KERNEL_PREBUILT_PATH}/${CERT_PATH}/signing_key.pem \
  ${KERNEL_PREBUILT_PATH}/${CERT_PATH}/signing_key.x509 ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-trusted-adsprpc.ko
}
do_install() {
  install -d ${D}/include/linux
  install -d ${D}/usr/include
  install -d ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}
  install -d ${D}${sysconfdir}/modules-load.d

  cp -rf ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/include/* ${D}/usr/include/

  if [ "${@ '1' if d.getVar('TARGET_BOARD_PLATFORM') in d.getVar('ENABLED_TARGET_PLATFORMS').split() else '0'}" = "1" ]; then
      install -m 0644 ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-adsprpc.ko \
            -D ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/frpc-adsprpc.ko

      echo "frpc-adsprpc" > ${D}${sysconfdir}/modules-load.d/frpc_adsprpc.conf
  else
      install -m 0644 ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-trusted-adsprpc.ko \
            -D ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/frpc-trusted-adsprpc.ko

      echo "frpc-trusted-adsprpc" > ${D}${sysconfdir}/modules-load.d/frpc_adsprpc.conf
  fi

  install -Dm0644 ${B}/Module.symvers ${D}${includedir}/kernel-module-${BPN}/Module.symvers
}

do_deploy() {
  if [ "${@ '1' if d.getVar('TARGET_BOARD_PLATFORM') in d.getVar('ENABLED_TARGET_PLATFORMS').split() else '0'}" = "1" ]; then
      cp -rp ${S}/frpc-adsprpc.ko ${DEPLOYDIR}/
  else
      cp -rp ${WORKDIR}/frpc-trusted-adsprpc.ko ${DEPLOYDIR}/
  fi
}

addtask deploy after do_install
python () {
    if d.getVar("TARGET_BOARD_PLATFORM") in d.getVar("ENABLED_TARGET_PLATFORMS").split():
        bb.build.deltask('do_strip_and_sign_modules', d)
    else:
        bb.build.addtask('do_strip_and_sign_modules', 'do_install', 'do_compile', d)
}
FILES:${PN} += "${sysconfdir}/*"
FILES:${PN} += "${sysconfdir}/modules-load.d/frpc_adsprpc.conf"
FILES:${PN}-dev += "/include"
FILES:${PN}-dev += "/include/linux"
RM_WORK_EXCLUDE += "${PN}"
