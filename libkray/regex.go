package libkray

import "regexp"

// ValidRegex checks a routing expression using the same regexp engine as Xray.
func ValidRegex(pattern string) bool {
	_, err := regexp.Compile(pattern)
	return pattern != "" && err == nil
}
