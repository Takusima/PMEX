# Third-party source notice

PMEX includes the protocol/API module from FreeMAX:

- Upstream: https://github.com/rpopreapovle/FreeMAX
- Source commit: 3a59c65d78042d3ab1ca6f14de2093d1de32019d
- License: MIT (see LICENSE in this directory)

PMEX changes:
- Disabled protocol/frame debug logging by default.
- Replaced per-connection random device ID and hard-coded device metadata with a stable encrypted install ID and actual Android device metadata supplied by PMEX.

The FreeMAX application UI, cache, storage layer, analytics and notification code were not copied. PMEX uses the API module as an isolated protocol dependency.
