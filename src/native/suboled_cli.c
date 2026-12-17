// 動作確認用のコマンド（root で実行）。
//   suboled mode <0|1|2> [不在着信 未読 電波 電池 曜日]
//   suboled calling | close | backlight <0|1>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "suboled_common.h"

static int put_int(int nr, int v) {
    unsigned char b[4] = {v & 0xff, (v >> 8) & 0xff, (v >> 16) & 0xff, (v >> 24) & 0xff};
    return suboled_ioctl(nr, b, 4);
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "usage: suboled mode <0|1|2> [miss msg signal battery week] | calling | close | backlight <0|1>\n");
        return 2;
    }
    int r;
    if (!strcmp(argv[1], "mode") && argc >= 3) {
        unsigned char b[6] = {0};
        for (int i = 0; i < 6 && i + 2 < argc; i++) b[i] = (unsigned char)atoi(argv[i + 2]);
        r = suboled_ioctl(1, b, 6);
    } else if (!strcmp(argv[1], "calling")) {
        r = put_int(2, 1);
    } else if (!strcmp(argv[1], "close")) {
        r = put_int(3, 1);
    } else if (!strcmp(argv[1], "backlight") && argc >= 3) {
        r = put_int(5, atoi(argv[2]));
    } else {
        fprintf(stderr, "unknown command\n");
        return 2;
    }
    if (r < 0) {
        fprintf(stderr, "ioctl failed: %s\n", strerror(-r));
        return 1;
    }
    return 0;
}
