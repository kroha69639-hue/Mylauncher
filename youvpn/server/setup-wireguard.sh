#!/usr/bin/env bash
# Sets up a WireGuard server on your own Ubuntu/Debian VPS and prints a client config
# for You VPN (paste it into the app). Run as root: sudo bash setup-wireguard.sh
set -e
# Usage: sudo bash setup-wireguard.sh [Name]   e.g. Germany or Poland
NAME=${1:-Server}
[ "$EUID" -eq 0 ] || { echo "Run as root"; exit 1; }
apt-get update -y && apt-get install -y wireguard qrencode curl
IF=$(ip route get 1.1.1.1 | awk '{for(i=1;i<=NF;i++) if($i=="dev"){print $(i+1);exit}}')
IP=$(curl -s https://api.ipify.org)
PORT=51820
cd /etc/wireguard; umask 077
wg genkey | tee server.key | wg pubkey > server.pub
wg genkey | tee client.key | wg pubkey > client.pub
cat > wg0.conf <<CONF
[Interface]
Address = 10.66.66.1/24
ListenPort = $PORT
PrivateKey = $(cat server.key)
PostUp = iptables -A FORWARD -i wg0 -j ACCEPT; iptables -t nat -A POSTROUTING -o $IF -j MASQUERADE
PostDown = iptables -D FORWARD -i wg0 -j ACCEPT; iptables -t nat -D POSTROUTING -o $IF -j MASQUERADE

[Peer]
PublicKey = $(cat client.pub)
AllowedIPs = 10.66.66.2/32
CONF
echo 'net.ipv4.ip_forward=1' > /etc/sysctl.d/99-wg.conf; sysctl -p /etc/sysctl.d/99-wg.conf
systemctl enable --now wg-quick@wg0
CLIENT=$(cat <<CONF
[Interface]
PrivateKey = $(cat client.key)
Address = 10.66.66.2/32
DNS = 1.1.1.1

[Peer]
PublicKey = $(cat server.pub)
Endpoint = $IP:$PORT
AllowedIPs = 0.0.0.0/0, ::/0
PersistentKeepalive = 25
CONF
)
echo "$CLIENT" > /root/youvpn-$NAME.conf
echo; echo "=== Client config (saved to /root/youvpn-$NAME.conf) ==="; echo "$CLIENT"
echo; qrencode -t ansiutf8 <<< "$CLIENT" || true
echo "Open UDP port $PORT in your firewall/provider panel."
