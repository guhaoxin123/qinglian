package main

import (
	"encoding/base64"
	"encoding/json"
	"reflect"
	"strings"
	"testing"
)

const testUUID = "00112233-4455-6677-8899-aabbccddeeff"
const testPassword = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

// All synthetic fixtures use numeric loopback, including constructor-only tests.
func sampleVless() map[string]any {
	return map[string]any{"Type": "vless", "Server": "127.0.0.1", "Port": 443, "UUID": testUUID, "Network": "ws", "TLS": true, "SNI": "localhost", "ClientFingerprint": "chrome", "WSPath": "/synthetic", "WSHeaders": map[string]string{"Host": "localhost"}, "Encryption": "mlkem768x25519plus.random.0rtt." + base64.RawURLEncoding.EncodeToString(make([]byte, 32))}
}
func sampleQUIC(kind string) map[string]any {
	m := map[string]any{"Type": kind, "Server": "127.0.0.1", "Port": 443, "Password": "synthetic-only", "SNI": "localhost"}
	if kind == "tuic" { m["UUID"] = testUUID }
	return m
}
func parseMap(m map[string]any) (*Config, error) {
	b, err := json.Marshal(m)
	if err != nil { return nil, err }
	return parseConfig(b)
}
func TestSyntheticConstructors(t *testing.T) {
	fixtures := []map[string]any{sampleVless(), sampleQUIC("tuic"), sampleQUIC("hysteria2")}
	for _, m := range fixtures {
		c, err := parseMap(m)
		if err != nil { t.Fatal(err) }
		a, err := makeAdapter(c)
		if err != nil { t.Fatal(err) }
		if !a.SupportUDP() { t.Error("UDP missing") }
		_ = a.Close()
	}
}
func TestFailClosed(t *testing.T) {
	cases := []struct { key string; value any }{
		{"SkipCertVerify", true}, {"DisableSNI", true}, {"skip-cert-verify", true},
		{"RealityOpts", map[string]string{"public-key": "unsupported"}}, {"AllowInsecure", "true"},
		{"Flow", "xtls-rprx-vision-with-extra"}, {"Encryption", "mlkem768x25519plus.random.0rtt.invalid"},
		{"ClientFingerprint", "typo"}, {"Network", "xhttp"}, {"Port", 0}, {"Port", 65536},
		{"Port", "443"}, {"Port", 443.5}, {"Server", "localhost/path"}, {"Server", "-invalid"},
		{"Server", "foo..bar"}, {"Server", strings.Repeat("a", 64) + ".test"},
		{"WSPath", "/path\r\ninjected"}, {"WSPath", "/%0d%0ainjected"}, {"WSPath", "/%zz"},
		{"WSPath", "/?ed=1024"}, {"WSPath", "/?%65d=1"},
		{"WSHeaders", map[string]string{"Host": "localhost\r\ninjected"}},
		{"WSHeaders", map[string]string{"host": "localhost", "Host": "127.0.0.1"}},
		{"WSHeaders", map[string]string{"Host": "https://localhost/"}},
		{"WSHeaders", map[string]string{"Connection": "close"}},
		{"WSHeaders", map[string]string{"Sec-WebSocket-Protocol": "hidden-early-data"}},
		{"WSHeaders", map[string]string{"X-Test": "value\tvalue"}},
		{"ALPN", []string{""}}, {"ALPN", []string{"h2"}}, {"ALPN", []string{"http/1.1", "http/1.1"}},
		{"ALPN", []string{"with space"}}, {"ALPN", []string{strings.Repeat("a", 256)}},
		{"UUID", "not-uuid"}, {"Password", "unrelated"},
	}
	for _, tc := range cases {
		t.Run(tc.key+"/"+reflect.TypeOf(tc.value).String(), func(t *testing.T) {
			m := sampleVless(); m[tc.key] = tc.value
			if _, err := parseMap(m); err == nil { t.Fatalf("accepted forbidden field %s", tc.key) }
		})
	}
}
func TestExactKeysDuplicatesNullAndTypes(t *testing.T) {
	base := `"Type":"vless","Server":"127.0.0.1","Port":443,"UUID":"`+testUUID+`"`
	invalid := []string{
		"null", "{}", "[]", "{", `{`+base+`} {}`,
		`{`+base+`,"type":"vless"}`, `{`+base+`,"TYPE":"vless"}`,
		`{`+base+`,"Port":443}`, `{`+base+`,"\u0050ort":443}`,
		`{`+base+`,"TLS":null}`, `{`+base+`,"TLS":1}`, `{`+base+`,"TLS":"false"}`,
		`{`+base+`,"AllowInsecure":null}`, `{`+base+`,"AllowInsecure":true,"AllowInsecure":false}`,
		`{`+base+`,"WSHeaders":null}`, `{`+base+`,"ALPN":null}`, `{`+base+`,"ALPN":[null]}`,
		`{`+base+`,"ALPN":["h2",1]}`, `{`+base+`,"Password":null}`,
		`{`+base+`,"Network":"ws","WSHeaders":{"Host":"localhost","Host":"localhost"}}`,
		`{`+base+`,"Network":"ws","WSHeaders":{"Host":null}}`,
		`{`+base+`,"Password":"\ud800"}`,
	}
	for _, data := range invalid {
		if _, err := parseConfig([]byte(data)); err == nil { t.Errorf("accepted malformed schema: %s", data) }
	}
	if _, err := parseConfig(append([]byte(`{"Type":"`), 0xff)); err == nil { t.Error("accepted invalid UTF-8") }
	if _, err := parseConfig([]byte(" \n{"+base+"}\t")); err != nil { t.Errorf("valid surrounding whitespace rejected: %v", err) }
	for _, suffix := range []string{``, `.0`, `e0`} {
		data := strings.Replace(`{`+base+`}`, `"Port":443`, `"Port":443`+suffix, 1)
		_, err := parseConfig([]byte(data))
		if (suffix == "") != (err == nil) { t.Errorf("wrong integer type semantics for %s: %v", suffix, err) }
	}
}
func TestInsecurePolicyAndConstructorDefense(t *testing.T) {
	for _, kind := range []string{"vless", "tuic", "hysteria2"} {
		for _, allow := range []bool{false, true} {
			for _, request := range []bool{false, true} {
				m := sampleQUIC(kind)
				if kind == "vless" { m = sampleVless() }
				m["AllowInsecure"] = allow; m["SkipCertVerify"] = request
				c, err := parseMap(m)
				if request && !allow {
					if err != errTLS { t.Fatalf("%s bypass was not denied: %v", kind, err) }
					continue
				}
				if err != nil || c.SkipCertVerify != request { t.Fatalf("%s policy changed flags: %v", kind, err) }
				a, err := makeAdapter(c)
				if err != nil { t.Fatal(err) }
				// Scalar reflection (no unsafe) checks forwarding to pinned options.
				option := reflect.ValueOf(a).Elem().FieldByName("option").Elem()
				if option.FieldByName("SkipCertVerify").Bool() != request { t.Error("constructor changed TLS bypass") }
				_ = a.Close()
				c.AllowInsecure = false; c.SkipCertVerify = true
				if a, err := makeAdapter(c); err != errTLS { if a != nil { _ = a.Close() }; t.Error("direct constructor bypassed policy") }
			}
		}
	}
	for _, kind := range []string{"vless", "tuic", "hysteria2"} {
		m := sampleQUIC(kind); if kind == "vless" { m = sampleVless() }
		m["DisableSNI"] = true
		if _, err := parseMap(m); err != errTLS { t.Error("unauthorized DisableSNI not treated as bypass") }
		m["AllowInsecure"] = true
		c, err := parseMap(m)
		if kind != "tuic" { if err == nil { t.Error("DisableSNI accepted outside TUIC") }; continue }
		if err != nil { t.Fatal(err) }
		a, err := makeAdapter(c)
		if err != nil { t.Fatal(err) }
		tlsConfig := reflect.ValueOf(a).Elem().FieldByName("tlsConfig").Elem()
		if !tlsConfig.FieldByName("InsecureSkipVerify").Bool() || tlsConfig.FieldByName("ServerName").String() != "" { t.Error("TUIC DisableSNI forwarding changed") }
		_ = a.Close()
	}
}
func TestALPNAndQUICSemantics(t *testing.T) {
	for _, kind := range []string{"tuic", "hysteria2"} {
		for _, tc := range []struct { alpn []string; valid bool }{
			{[]string{}, true}, {[]string{"h3"}, true}, {[]string{"tuic-test"}, kind == "tuic"},
			{[]string{"h3", "h2"}, kind == "tuic"}, {[]string{"h3", "h3"}, false}, {[]string{"h3\x7f"}, false},
		} {
			m := sampleQUIC(kind); m["ALPN"] = tc.alpn
			c, err := parseMap(m)
			if (err == nil) != tc.valid { t.Fatalf("%s ALPN %v: %v", kind, tc.alpn, err) }
			if err != nil { continue }
			if !c.TLS || (len(tc.alpn) == 0 && c.ALPN != nil) { t.Error("QUIC defaults lost") }
			a, err := makeAdapter(c)
			if err != nil { t.Fatal(err) }
			_ = a.Close()
		}
		m := sampleQUIC(kind); m["TLS"] = false
		if _, err := parseMap(m); err == nil { t.Error("explicit plaintext QUIC accepted") }
		m["TLS"] = true
		if _, err := parseMap(m); err != nil { t.Fatal(err) }
	}
	m := sampleVless(); m["WSHeaders"] = map[string]string{"host": "localhost:8443"}; delete(m, "SNI")
	c, err := parseMap(m)
	if err != nil || c.SNI != "localhost" || c.WSHeaders["Host"] != "localhost:8443" { t.Fatalf("WS host authority normalization: %v", err) }
	m = sampleVless(); m["Network"] = "h2"; delete(m, "WSPath"); delete(m, "WSHeaders")
	c, err = parseMap(m)
	if err != nil || c.H2Path != "/" || len(c.H2Host) != 1 { t.Fatalf("H2 defaults: %v", err) }
	m["ALPN"] = []string{"http/1.1"}
	if _, err := parseMap(m); err == nil { t.Error("ignored H2 ALPN accepted") }
}
func TestConfigSizeAndCredentialBounds(t *testing.T) {
	for _, b := range [][]byte{nil, make([]byte, maxConfigSize+1)} { if _, err := parseConfig(b); err == nil { t.Error("config size not bounded") } }
	for _, password := range []string{"", strings.Repeat("a", 63), strings.Repeat("a", 65), strings.Repeat("A", 64), strings.Repeat("z", 64)} {
		if validLocalPassword(password) { t.Error("invalid local password accepted") }
	}
	if !validLocalPassword(testPassword) { t.Fatal("valid local password rejected") }
}
