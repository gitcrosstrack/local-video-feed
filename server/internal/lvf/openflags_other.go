//go:build !linux

package lvf

import "os"

const rootedReadFlags = os.O_RDONLY
