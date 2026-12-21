// SPDX-License-Identifier: GPL-3.0-or-later
// The test program toolchain-kit-check.sh builds on the device with the Toolchain kit. It's built twice from this one
// file, the way the game is:
//   - without KIT_TEST_MAIN: a shared library, linked with Upstream's Android link flags for libmain.so
//     (launcher_src/options.odin link_option_flags). Its one function uses each kind of library the game links:
//     libc (snprintf, strtoull), libm (sqrt), and Clang's runtime from the sysroot's builtins/ (a 128-bit division,
//     which AArch64 has no instruction for, so Clang calls __udivti3)
//   - with KIT_TEST_MAIN: a program that loads the library and prints that function's line
// The values come from the command line, so the compiler can't work the answer out ahead of time and drop the calls.
// The same file built by the NDK's Clang on the PC gives the reference line that the kit's build must print.
#include <math.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>

int kit_test_line(char *out, size_t size, const char *arg);

#ifndef KIT_TEST_MAIN
__attribute__((visibility("default"))) int kit_test_line(char *out, size_t size, const char *arg) {
	unsigned long long n = strtoull(arg, NULL, 10);
	unsigned __int128 big = ((unsigned __int128)n << 64) | 0x0123456789abcdefULL;
	unsigned __int128 quotient = big / (unsigned __int128)(n * 1000003ULL + 7);
	return snprintf(out, size, "kit test: sqrt(%llu) = %.6f, quotient %llu", n, sqrt((double)n),
	                (unsigned long long)quotient);
}
#else
int main(int argc, char **argv) {
	char line[160];
	kit_test_line(line, sizeof line, argc > 1 ? argv[1] : "2");
	puts(line);
	return 0;
}
#endif
