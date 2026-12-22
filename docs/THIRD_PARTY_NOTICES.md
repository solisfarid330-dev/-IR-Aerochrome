# Third-party notices

## LibRaw

This application builds against LibRaw 0.21.3 from
https://github.com/LibRaw/LibRaw (pinned in the native CMake build).

LibRaw is available under either the GNU Lesser General Public License
version 2.1 or the Common Development and Distribution License version 1.0.
See the upstream `LICENSE.LGPL` and `LICENSE.CDDL` files for the complete
license texts and notices.

This project does not modify LibRaw source code. The Android build currently
links LibRaw as a static library into the application's native shared library.
Before distributing an APK, include the applicable license text and satisfy
the chosen license's notice and relinking/source obligations.
