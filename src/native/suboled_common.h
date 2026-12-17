// /dev/suboled_spi（サブ画面ドライバ）への ioctl。
// 純正 Android 13 の libandroid_runtime.so を逆アセンブルして調べた番号:
//   nr 1: 表示モード（6 バイト: モード, 値1..5）
//   nr 2: 通話中表示（int 1）
//   nr 3: 表示を閉じる（int 1）
//   nr 5: バックライト（int 0/1）
#pragma once
#include <errno.h>
#include <fcntl.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define SUBOLED_DEV "/dev/suboled_spi"
#define SUBOLED_MAGIC 0x92

static int suboled_ioctl(int nr, const void *buf, unsigned len) {
    if (len == 0 || len > 64) return -EINVAL;
    int fd = open(SUBOLED_DEV, O_RDWR | O_CLOEXEC);
    if (fd < 0) return -errno;
    unsigned char tmp[64];
    const unsigned char *src = (const unsigned char *)buf;
    for (unsigned i = 0; i < len; i++) tmp[i] = src[i];
    int r = ioctl(fd, _IOC(_IOC_WRITE, SUBOLED_MAGIC, nr, len), tmp);
    int e = errno;
    close(fd);
    return r < 0 ? -e : r;
}
