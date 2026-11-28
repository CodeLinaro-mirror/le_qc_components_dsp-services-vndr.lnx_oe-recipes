DESCRIPTION = "Fastrpc Kernel drivers"
LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://include/linux/fastrpc.h;beginline=1;endline=4;md5=acb731fae05ccd6f44205970f6e3abed"

SUMMARY = "adsprpc-kernel libraries"

inherit autotools linux-kernel-base deploy

PR = "r0"

DEPENDS = "rsync-native"
DEPENDS += "bc-native bison-native"

do_configure[depends] += "virtual/kernel:do_shared_workdir"

FILESPATH   =+ "${WORKSPACE}:"
SRC_URI     =  "file://vendor/qcom/opensource/dsp-kernel/"
SRC_URI     += "file://start_dsp_le"
SRC_URI     += "file://dsp.service"

S = "${UNPACKDIR}/vendor/qcom/opensource/dsp-kernel"

EXTRA_OEMAKE += "TARGET_SUPPORT=${BASEMACHINE}"

ENABLED_TARGET_PLATFORMS = "pebble-le kalama-le"

# Install start_dsp_le into /usr/sbin/initscripts for all machines
START_DSP_LE_DIR = "${sbindir}/initscripts"

# Disable parallel make
PARALLEL_MAKE = ""

# Disable parallel make
PARALLEL_MAKE = "-j1"

STRIP_VERSION = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', '${KP_STRIP_VERSION}', '9.3.0', d)}"
SIGN_PATH = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', 'dist', '../msm-kernel/scripts', d)}"
CERT_PATH = "${@bb.utils.contains('MACHINE_FEATURES', 'qti-vm-target', 'dist', '../msm-kernel/certs', d)}"
LD_PATH = "${@oe.utils.conditional('KERNEL_TOOLS_USES_MUSLC', 'True', "${LD_PATH_MUSLC}", "${LD_PATH_GLIBC}", d)}"
GCCVER_AVAILABLE := "${@''.join(filter(lambda x: x != '%', '${GCCVERSION}'))}.0"
STRIP_VERSION = "${GCCVER_AVAILABLE}"

do_compile[lockfiles] = "${TMPDIR}/build_modules.lock"

do_configure() {
  cp -f ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Makefile.am ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Makefile
  cp -f ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Kbuild.am ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/Kbuild
}

do_compile() {
  cd ${WORKSPACE}/kernel-${PREFERRED_VERSION_linux-msm}/kernel_platform  &&

  # build_module.sh runs 'ln -fs ../../vendor' here, which fails if a stale
  # real 'vendor' directory exists. Remove it if it holds only links/dirs.
  if [ -d vendor ] && [ ! -L vendor ]; then
    if [ -n "$(find vendor -type f -print -quit)" ]; then
      bbfatal "kernel_platform/vendor is a directory with regular files; expected a symlink to ../../vendor"
    fi
    bbwarn "Removing stale kernel_platform/vendor directory"
    rm -rf vendor
  fi

  BUILD_CONFIG=${KERNEL_BUILD_CONFIG} \
  EXT_MODULES=../../vendor/qcom/opensource/dsp-kernel \
  ENABLE_DDK_BUILD=${DDK_BUILD} \
  TARGET_BOARD_PLATFORM=${TARGET_BOARD_PLATFORM} \
  VARIANT=${KERNEL_DEFCONFIG_VARIANT} \
  ROOTDIR=${WORKSPACE}/ \
  MODULE_OUT=${WORKDIR}/vendor/qcom/opensource/dsp-kernel \
  OUT_DIR=temp_out_dir \
  KERNEL_KIT=${KERNEL_OUT_PATH}/ \
  KERNEL_UAPI_HEADERS_DIR=${STAGING_KERNEL_BUILDDIR} \
  CONFIG_MSM_ADSPRPC_TRUSTED=1 \
  ./build/build_module.sh
}

do_strip_and_sign_modules() {
  # Check if unstripped modules tarball exists
  if [ -f "${S}/unstripped_modules.tar.gz" ]; then
    # Extract unstripped modules for debugging/development
    tar -xvf ${S}/unstripped_modules.tar.gz -C ${WORKDIR}/
    install -m 0755 ${WORKDIR}/unstripped/frpc-trusted-adsprpc.ko -D ${WORKDIR}/frpc-trusted-adsprpc.ko
  else
    # In case of old build system this ko is unstripped already, so just copy it.
    install -m 0755 ${S}/frpc-trusted-adsprpc.ko -D ${WORKDIR}/frpc-trusted-adsprpc.ko
  fi
  # strip debug symbols and sign the module
  ${STAGING_DIR_NATIVE}/usr/libexec/aarch64-oe-linux/gcc/aarch64-oe-linux/${STRIP_VERSION}/strip \
        --strip-debug ${S}/frpc-trusted-adsprpc.ko

  LD_LIBRARY_PATH=${LD_PATH} \
  ${KERNEL_PREBUILT_PATH}/${SIGN_PATH}/sign-file sha1 ${KERNEL_PREBUILT_PATH}/${CERT_PATH}/signing_key.pem \
  ${KERNEL_PREBUILT_PATH}/${CERT_PATH}/signing_key.x509 ${S}/frpc-trusted-adsprpc.ko
}

do_install() {
  install -d ${D}${START_DSP_LE_DIR}
  install -d ${D}${systemd_unitdir}/system/multi-user.target.wants/
  install -d ${D}/include/linux
  install -d ${D}/usr/include
  install -d ${D}${libdir}/modules/
  cp -rf ${WORKSPACE}/vendor/qcom/opensource/dsp-kernel/include/uapi/ ${D}/usr/include
  install -m 755 ${UNPACKDIR}/start_dsp_le ${D}${START_DSP_LE_DIR}

  if [ "${@ '1' if d.getVar('TARGET_BOARD_PLATFORM') in d.getVar('ENABLED_TARGET_PLATFORMS').split() else '0'}" = "1" ]; then
      cp -rp ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-adsprpc.ko ${D}${libdir}/modules/frpc-adsprpc.ko
      chown 0:0 ${D}${libdir}/modules/frpc-adsprpc.ko
  else
      cp -rp ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-trusted-adsprpc.ko ${D}${libdir}/modules/frpc-trusted-adsprpc.ko
      chown 0:0 ${D}${libdir}/modules/frpc-trusted-adsprpc.ko
  fi

  install -m 0644 ${UNPACKDIR}/dsp.service -D ${D}${systemd_unitdir}/system/dsp.service
  sed -i "s|/etc/initscripts/start_dsp_le|${START_DSP_LE_DIR}/start_dsp_le|g" \
    ${D}${systemd_unitdir}/system/dsp.service
  ln -sf ${systemd_unitdir}/system/dsp.service ${D}${systemd_unitdir}/system/multi-user.target.wants/dsp.service
}

do_deploy() {
  if [ "${@ '1' if d.getVar('TARGET_BOARD_PLATFORM') in d.getVar('ENABLED_TARGET_PLATFORMS').split() else '0'}" = "1" ]; then
      cp -rp ${WORKDIR}/vendor/qcom/opensource/dsp-kernel/frpc-adsprpc.ko ${DEPLOYDIR}/
  else
      cp -rp ${WORKDIR}/frpc-trusted-adsprpc.ko ${DEPLOYDIR}/
  fi
}

addtask do_deploy after do_install

python () {
    if d.getVar("TARGET_BOARD_PLATFORM") in d.getVar("ENABLED_TARGET_PLATFORMS").split():
        bb.build.deltask('do_strip_and_sign_modules', d)
    else:
        bb.build.addtask('do_strip_and_sign_modules', 'do_install', 'do_compile', d)
}

FILES:${PN} += "${sysconfdir}/*"
FILES:${PN} += "${START_DSP_LE_DIR}/start_dsp_le"
FILES:${PN} += "${libdir}/modules/*"
FILES:${PN} += "${systemd_unitdir}/system/dsp.service"
FILES:${PN} += "${systemd_unitdir}/system/multi-user.target.wants/dsp.service"
FILES:${PN}-dev += "/include"
FILES:${PN}-dev += "/include/linux"

RM_WORK_EXCLUDE += "${PN}"