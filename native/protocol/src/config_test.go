package main

import (
 "encoding/base64"
 "encoding/json"
 "testing"
)
func sampleVless()map[string]any{return map[string]any{"Type":"vless","Server":"example.org","Port":443,"UUID":"00112233-4455-6677-8899-aabbccddeeff","Network":"ws","TLS":true,"SNI":"example.org","ClientFingerprint":"chrome","WSPath":"/synthetic","WSHeaders":map[string]string{"Host":"example.org"},"Encryption":"mlkem768x25519plus.random.0rtt."+base64.RawURLEncoding.EncodeToString(make([]byte,32))}}
func parseMap(m map[string]any)(*Config,error){b,e:=json.Marshal(m);if e!=nil{return nil,e};return parseConfig(b)}
func TestSyntheticConstructors(t *testing.T){
 fixtures:=[]map[string]any{sampleVless(),{"Type":"tuic","Server":"example.org","Port":443,"UUID":"00112233-4455-6677-8899-aabbccddeeff","Password":"test-only-not-a-secret","SNI":"example.org","UDPRelayMode":"native","CongestionController":"bbr"},{"Type":"hysteria2","Server":"example.org","Port":443,"Password":"test-only-not-a-secret","SNI":"example.org"}}
 for _,m:=range fixtures{c,e:=parseMap(m);if e!=nil{t.Fatal(e)};a,e:=makeAdapter(c);if e!=nil{t.Fatal(e)};if !a.SupportUDP(){t.Fatal("UDP missing")};_ = a.Close()}
}
func TestFailClosed(t *testing.T){
 cases:=[]struct{k string;v any}{{"SkipCertVerify",true},{"DisableSNI",true},{"skip-cert-verify",true},{"RealityOpts",map[string]string{"public-key":"not-supported"}},{"Flow","xtls-rprx-vision-with-extra"},{"Encryption","mlkem768x25519plus.random.0rtt.invalid"},{"ClientFingerprint","typo"},{"Network","xhttp"},{"Port",0},{"Port",65536},{"Server","example.org/path"},{"WSPath","/path\r\ninjected"},{"WSHeaders",map[string]string{"Host":"example.org\r\ninjected"}},{"ALPN",[]string{""}},{"UUID","not-uuid"}}
 for _,v:=range cases{m:=sampleVless();m[v.k]=v.v;if _,e:=parseMap(m);e==nil{t.Errorf("accepted forbidden %s",v.k)}}
 for _,b:=range []string{"null","{}","[]","{","{\"Type\":\"vless\"} {}"}{if _,e:=parseConfig([]byte(b));e==nil{t.Error("accepted invalid JSON")}}
}
func TestTuicNoHiddenTLSBypass(t *testing.T){
 for _,flag:=range []string{"SkipCertVerify","DisableSNI"}{m:=map[string]any{"Type":"tuic","Server":"example.org","Port":443,"UUID":"00112233-4455-6677-8899-aabbccddeeff","Password":"test-only",flag:true};if _,e:=parseMap(m);e!=errTLS{t.Fatalf("did not reject %s",flag)}}
}
func TestConfigSizeBound(t *testing.T){if _,e:=parseConfig(make([]byte,32769));e==nil{t.Fatal("unbounded configuration")}}
