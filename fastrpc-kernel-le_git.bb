DESCRIPTION = "Fastrpc Kernel driver"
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

S = "${WORKDIR}/vendor/qcom/opensource/dsp-kernel"

EXTRA_OEMAKE += "TARGET_SUPPORT=${BASEMACHINE}"

# Disable parallel make
PARALLEL_MAKE = "-j1"

KERNEL_VERSION = "${@get_kernelversion_file("${STAGING_KERNEL_BUILDDIR}")}"
EXT_MODULES = "${@os.path.relpath("${S}", "${KERNEL_PLATFORM_PATH}")}"

do_compile[lockfiles] = "${TMPDIR}/build_modules.lock"

do_compile() {
  cd ${KERNEL_PLATFORM_PATH}
  BUILD_CONFIG=msm-kernel/${KERNEL_CONFIG} \
  EXT_MODULES=../../vendor/qcom/opensource/dsp-kernel \
  MODULE_OUT=${WORKDIR}/vendor/qcom/opensource/dsp-kernel \
  OUT_DIR=temp_out_dir \
  KERNEL_KIT=${KERNEL_OUT_PATH}/ \
  KERNEL_UAPI_HEADERS_DIR=${STAGING_KERNEL_BUILDDIR} \
  INPLACE_COMPILE=y \
  ./build/build_module.sh
}

do_install() {
  install -d ${D}${includedir}/linux
  install -d ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}
  install -d ${D}${sysconfdir}/modules-load.d

  install -m 0755 ${S}/include/linux/fastrpc.h ${D}${includedir}/linux
  install -m 0755 ${S}/frpc-adsprpc.ko \
        -D ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/frpc-adsprpc.ko

  echo "frpc-adsprpc" > ${D}${sysconfdir}/modules-load.d/frpc_adsprpc.conf

  install -m 0644 ${S}/Module.symvers -D ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/fastrpc-kernel/Module.symvers
}

do_deploy() {
  install -d ${DEPLOYDIR}/kernel_modules
  for kmod in $(find ${D} -name "*.ko") ; do
    install -m 0644 $kmod ${DEPLOYDIR}/kernel_modules
  done
}

addtask do_deploy after do_install

FILES:${PN} += "${sysconfdir}/*"
FILES:${PN} += "${nonarch_base_libdir}/modules/${KERNEL_VERSION}/*"
FILES:${PN} += "${sysconfdir}/modules-load.d/frpc_adsprpc.conf"
FILES:${PN}-dev += "${includedir}"
FILES:${PN}-dev += "${includedir}/linux"
