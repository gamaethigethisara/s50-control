// Edge via Dialog: sends Microsoft Edge's traffic through one network adapter (for example a
// USB Wi-Fi card joined to the Dialog 4G CPE) while every other app keeps using the laptop's
// normal connection (for example the ZLT S50's Wi-Fi).
//
// How it works: a small SOCKS5 proxy on 127.0.0.1 opens every connection, and its DNS lookups,
// from the chosen adapter's IP address, so Windows sends them out of that adapter. Edge is
// started with --proxy-server pointing at it, in its own profile so a normal Edge window can
// stay open beside it. The chosen adapter is also given a high route metric once, so it never
// becomes the laptop's default route.
package main

import (
	"bufio"
	"context"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
)

const (
	listenAddr = "127.0.0.1:18080"
	highMetric = 500
)

type adapter struct {
	name  string
	index int
	ip    net.IP
	ipnet *net.IPNet
}

var (
	bytesDown atomic.Int64
	bytesUp   atomic.Int64
	active    atomic.Int64
)

func main() {
	// Elevated helper mode: only sets the route metric, then exits.
	if len(os.Args) == 3 && os.Args[1] == "--set-metric" {
		idx, _ := strconv.Atoi(os.Args[2])
		err := runPS(fmt.Sprintf("Set-NetIPInterface -InterfaceIndex %d -AddressFamily IPv4 -InterfaceMetric %d", idx, highMetric))
		if err != nil {
			fmt.Println("Could not set the metric:", err)
			time.Sleep(4 * time.Second)
		}
		return
	}

	fmt.Println("=== Edge via Dialog ===")
	fmt.Println("Edge goes through the adapter you choose. Everything else uses your normal connection.")
	fmt.Println()

	ad, err := chooseAdapter()
	if err != nil {
		fail(err)
	}
	fmt.Printf("Edge adapter: %s (%s)\n", ad.name, ad.ip)

	keepOffDefaultRoute(ad)

	d := newDialer(ad)

	ln, err := net.Listen("tcp", listenAddr)
	if err != nil {
		fail(fmt.Errorf("can't start the proxy on %s (is Edge via Dialog already open?): %w", listenAddr, err))
	}
	go serve(ln, d)

	// Show both public addresses, so it's easy to see the split works.
	edgeIP := publicIP(d.dial)
	otherIP := publicIP((&net.Dialer{Timeout: 10 * time.Second}).DialContext)
	fmt.Printf("Edge's internet address:      %s\n", edgeIP)
	fmt.Printf("Other apps' internet address: %s\n", otherIP)
	if edgeIP == "unknown" {
		fmt.Println("Warning: no internet through this adapter. Check that it's connected to the CPE.")
	}
	fmt.Println()

	if err := launchEdge(); err != nil {
		fmt.Println("Could not start Edge:", err)
	} else {
		fmt.Println("Edge (Dialog) is open. Use that Edge window; your normal Edge stays on the usual connection.")
	}
	fmt.Println("Keep this window open while you use Edge (Dialog). Close it to stop.")
	fmt.Println()

	for {
		fmt.Printf("\rEdge traffic: down %s, up %s, %d open connections     ",
			human(bytesDown.Load()), human(bytesUp.Load()), active.Load())
		time.Sleep(2 * time.Second)
	}
}

func fail(err error) {
	fmt.Println()
	fmt.Println("Error:", err)
	fmt.Println("Press Enter to close.")
	bufio.NewReader(os.Stdin).ReadString('\n')
	os.Exit(1)
}

// ---------- Adapter choice ----------

func listAdapters() []adapter {
	var out []adapter
	ifs, _ := net.Interfaces()
	for _, it := range ifs {
		if it.Flags&net.FlagUp == 0 || it.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, _ := it.Addrs()
		for _, a := range addrs {
			ipn, ok := a.(*net.IPNet)
			if !ok || ipn.IP.To4() == nil || ipn.IP.IsLinkLocalUnicast() {
				continue
			}
			out = append(out, adapter{name: it.Name, index: it.Index, ip: ipn.IP.To4(), ipnet: ipn})
		}
	}
	return out
}

func settingsPath() string {
	exe, _ := os.Executable()
	return filepath.Join(filepath.Dir(exe), "edge-via-dialog.txt")
}

func chooseAdapter() (adapter, error) {
	list := listAdapters()
	if len(list) < 2 {
		return adapter{}, errors.New("this laptop needs two connected networks (for example the built-in Wi-Fi on the S50 and the USB Wi-Fi on the Dialog CPE)")
	}
	// 1. The adapter used last time.
	if b, err := os.ReadFile(settingsPath()); err == nil {
		saved := strings.TrimSpace(string(b))
		for _, a := range list {
			if a.name == saved {
				return a, nil
			}
		}
	}
	// 2. The only adapter on 192.168.1.x (the Dialog CPE's network).
	var cpe []adapter
	for _, a := range list {
		if a.ip[0] == 192 && a.ip[1] == 168 && a.ip[2] == 1 {
			cpe = append(cpe, a)
		}
	}
	if len(cpe) == 1 {
		save(cpe[0])
		return cpe[0], nil
	}
	// 3. Ask.
	fmt.Println("Which network should Edge use?")
	for i, a := range list {
		fmt.Printf("  %d) %s  %s\n", i+1, a.name, a.ip)
	}
	fmt.Print("Type the number and press Enter: ")
	line, _ := bufio.NewReader(os.Stdin).ReadString('\n')
	n, err := strconv.Atoi(strings.TrimSpace(line))
	if err != nil || n < 1 || n > len(list) {
		return adapter{}, errors.New("no network chosen")
	}
	save(list[n-1])
	return list[n-1], nil
}

func save(a adapter) { _ = os.WriteFile(settingsPath(), []byte(a.name), 0o644) }

// ---------- Route metric ----------

func runPS(cmd string) error {
	c := exec.Command("powershell", "-NoProfile", "-NonInteractive", "-Command", cmd)
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	out, err := c.CombinedOutput()
	if err != nil {
		return fmt.Errorf("%v: %s", err, strings.TrimSpace(string(out)))
	}
	return nil
}

func psOutput(cmd string) string {
	c := exec.Command("powershell", "-NoProfile", "-NonInteractive", "-Command", cmd)
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	out, _ := c.Output()
	return strings.TrimSpace(string(out))
}

// Makes sure the Edge adapter is never the laptop's default route, so other apps keep using the
// normal connection. Needs administrator rights once; Windows asks for them.
func keepOffDefaultRoute(a adapter) {
	cur, _ := strconv.Atoi(psOutput(fmt.Sprintf(
		"(Get-NetIPInterface -InterfaceIndex %d -AddressFamily IPv4).InterfaceMetric", a.index)))
	if cur >= highMetric {
		return
	}
	fmt.Println("Setting this adapter so other apps don't use it (Windows will ask for permission once)…")
	exe, _ := os.Executable()
	err := runPS(fmt.Sprintf("Start-Process -FilePath '%s' -ArgumentList '--set-metric %d' -Verb RunAs -Wait",
		strings.ReplaceAll(exe, "'", "''"), a.index))
	if err != nil {
		fmt.Println("Skipped (permission not given). Other apps might also use this adapter.")
	}
}

// ---------- Dialing through the chosen adapter ----------

type dialer struct {
	local   net.IP
	dnsList []string
}

func newDialer(a adapter) *dialer {
	gw := make(net.IP, 4)
	copy(gw, a.ipnet.IP.Mask(a.ipnet.Mask).To4())
	gw[3] = 1 // the CPE is the .1 of its network
	return &dialer{local: a.ip, dnsList: []string{gw.String(), "8.8.8.8", "1.1.1.1"}}
}

func (d *dialer) resolver(server string) *net.Resolver {
	return &net.Resolver{
		PreferGo: true,
		Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
			var la net.Addr = &net.UDPAddr{IP: d.local}
			if strings.HasPrefix(network, "tcp") {
				la = &net.TCPAddr{IP: d.local}
			}
			nd := net.Dialer{LocalAddr: la, Timeout: 5 * time.Second}
			return nd.DialContext(ctx, network, net.JoinHostPort(server, "53"))
		},
	}
}

func (d *dialer) lookup(ctx context.Context, host string) ([]net.IP, error) {
	if ip := net.ParseIP(host); ip != nil {
		return []net.IP{ip}, nil
	}
	var lastErr error
	for _, s := range d.dnsList {
		ips, err := d.resolver(s).LookupIP(ctx, "ip4", host)
		if err == nil && len(ips) > 0 {
			return ips, nil
		}
		lastErr = err
	}
	return nil, lastErr
}

func (d *dialer) dial(ctx context.Context, _, address string) (net.Conn, error) {
	host, port, err := net.SplitHostPort(address)
	if err != nil {
		return nil, err
	}
	ips, err := d.lookup(ctx, host)
	if err != nil {
		return nil, err
	}
	nd := net.Dialer{LocalAddr: &net.TCPAddr{IP: d.local}, Timeout: 15 * time.Second}
	for _, ip := range ips {
		if ip.To4() == nil {
			continue
		}
		c, e := nd.DialContext(ctx, "tcp4", net.JoinHostPort(ip.String(), port))
		if e == nil {
			return c, nil
		}
		err = e
	}
	if err == nil {
		err = errors.New("no IPv4 address")
	}
	return nil, err
}

// ---------- SOCKS5 proxy (CONNECT only) ----------

func serve(ln net.Listener, d *dialer) {
	for {
		c, err := ln.Accept()
		if err != nil {
			continue
		}
		go handle(c, d)
	}
}

func handle(c net.Conn, d *dialer) {
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(30 * time.Second))
	buf := make([]byte, 262)

	if _, err := io.ReadFull(c, buf[:2]); err != nil || buf[0] != 5 {
		return
	}
	if _, err := io.ReadFull(c, buf[:int(buf[1])]); err != nil {
		return
	}
	c.Write([]byte{5, 0}) // no authentication

	if _, err := io.ReadFull(c, buf[:4]); err != nil {
		return
	}
	if buf[1] != 1 { // only CONNECT
		c.Write([]byte{5, 7, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	var host string
	switch buf[3] {
	case 1:
		if _, err := io.ReadFull(c, buf[:4]); err != nil {
			return
		}
		host = net.IP(buf[:4]).String()
	case 3:
		if _, err := io.ReadFull(c, buf[:1]); err != nil {
			return
		}
		n := int(buf[0])
		if _, err := io.ReadFull(c, buf[:n]); err != nil {
			return
		}
		host = string(buf[:n])
	case 4:
		if _, err := io.ReadFull(c, buf[:16]); err != nil {
			return
		}
		host = net.IP(buf[:16]).String()
	default:
		c.Write([]byte{5, 8, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	if _, err := io.ReadFull(c, buf[:2]); err != nil {
		return
	}
	port := binary.BigEndian.Uint16(buf[:2])

	ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	up, err := d.dial(ctx, "tcp", net.JoinHostPort(host, strconv.Itoa(int(port))))
	cancel()
	if err != nil {
		c.Write([]byte{5, 4, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	defer up.Close()
	c.Write([]byte{5, 0, 0, 1, 0, 0, 0, 0, 0, 0})
	_ = c.SetDeadline(time.Time{})

	active.Add(1)
	defer active.Add(-1)
	done := make(chan struct{}, 2)
	go func() { n, _ := io.Copy(up, c); bytesUp.Add(n); closeWrite(up); done <- struct{}{} }()
	go func() { n, _ := io.Copy(c, up); bytesDown.Add(n); closeWrite(c); done <- struct{}{} }()
	<-done
	<-done
}

func closeWrite(c net.Conn) {
	if tc, ok := c.(*net.TCPConn); ok {
		tc.CloseWrite()
	}
}

// ---------- Helpers ----------

func publicIP(dial func(context.Context, string, string) (net.Conn, error)) string {
	cl := &http.Client{Timeout: 10 * time.Second, Transport: &http.Transport{DialContext: dial}}
	resp, err := cl.Get("https://api.ipify.org")
	if err != nil {
		return "unknown"
	}
	defer resp.Body.Close()
	b, _ := io.ReadAll(io.LimitReader(resp.Body, 64))
	return strings.TrimSpace(string(b))
}

func launchEdge() error {
	var path string
	for _, base := range []string{os.Getenv("ProgramFiles(x86)"), os.Getenv("ProgramFiles"), os.Getenv("LOCALAPPDATA")} {
		if base == "" {
			continue
		}
		p := filepath.Join(base, "Microsoft", "Edge", "Application", "msedge.exe")
		if _, err := os.Stat(p); err == nil {
			path = p
			break
		}
	}
	if path == "" {
		return errors.New("msedge.exe not found")
	}
	profile := filepath.Join(os.Getenv("LOCALAPPDATA"), "EdgeViaDialog")
	return exec.Command(path,
		"--proxy-server=socks5://"+listenAddr,
		"--user-data-dir="+profile,
		"--no-first-run",
		"--no-default-browser-check",
	).Start()
}

func human(n int64) string {
	switch {
	case n >= 1<<30:
		return fmt.Sprintf("%.2f GB", float64(n)/(1<<30))
	case n >= 1<<20:
		return fmt.Sprintf("%.1f MB", float64(n)/(1<<20))
	default:
		return fmt.Sprintf("%d KB", n/1024)
	}
}
