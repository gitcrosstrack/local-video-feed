//go:build linux

package lvf

import (
	"os"
	"syscall"
)

// Root.Open does not add O_LARGEFILE. Linux ARM needs it for files over 2 GiB.
// Keep the rooted open so the large-file fix does not weaken path confinement.
const rootedReadFlags = os.O_RDONLY | syscall.O_LARGEFILE
