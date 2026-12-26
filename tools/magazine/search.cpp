// Finds magazine-style grids: see README.md in this folder.
//
// 1. Simulated annealing picks where the inside clue cells go: cost() wants long words, no lone letters and an expected
//    number of solutions large enough to be fillable.
// 2. Fill fills the shape: backtracking on bit sets with arc consistency, like Fill.kt, but it also looks at how many
//    crossing words each candidate leaves.
// 3. Then it repeatedly clears a few neighbouring words and refills them with cheaper (better known) ones.
#include <bits/stdc++.h>
using namespace std;
typedef unsigned long long u64;
typedef uint32_t u32;
int W = 9, H = 13, PW = 3, PH = 4, B = 10, LG = 0;
double EASE = 25;
const int L = 31;
static const char* AL[31] = {"А", "Б", "В", "Г", "Д", "Ѓ", "Е", "Ж", "З", "Ѕ", "И", "Ј", "К", "Л", "Љ", "М",
                             "Н", "Њ", "О", "П", "Р", "С", "Т", "Ќ", "У", "Ф", "Х", "Ц", "Ч", "Џ", "Ш"};
map<string, int> LI;
mt19937_64 rng;
double U() { return (rng() >> 11) * 0x1p-53; }
vector<int> dec(const string& s) {
  vector<int> r;
  for (size_t i = 0; i < s.size(); i += 2) {
    auto it = LI.find(s.substr(i, 2));
    if (it == LI.end()) return {};
    r.push_back(it->second);
  }
  return r;
}
struct Len {
  vector<array<signed char, 14>> w;
  vector<float> c;
  int n = 0, k = 0;
  vector<u64> m;
  u64* mask(int p, int l) { return &m[(size_t)(p * L + l) * k]; }
} T[14];
struct Slot {
  int len, start, dir;
};
struct Shape {
  vector<int> kind;
  vector<Slot> s;
};  // 0 letter 1 clue 2 pic
bool frame(int r, int c) {
  if (r < PH && c >= W - PW) return false;
  return r == 0 || c == 0 || (r == PH && c >= W - PW);
}
void slots(Shape& h) {
  h.s.clear();
  for (int d = 0; d < 2; d++) {
    int st = d ? W : 1;
    for (int i = 0; i < (d ? W : H); i++) {
      int run = 0;
      for (int j = 0; j <= (d ? H : W); j++) {
        int x = d ? j * W + i : i * W + j;
        if (j < (d ? H : W) && h.kind[x] == 0)
          run++;
        else {
          if (run >= 2) h.s.push_back({run, x - run * st, d});
          run = 0;
        }
      }
    }
  }
}
double lnN[14];
double noise[400];
double cost(Shape& h, int pl) {
  slots(h);
  double c = 0, sol = 0;
  static int used[400];
  fill(used, used + W * H, 0);
  int pf = 0;
  for (auto& s : h.s) {
    c += s.len == 2 ? 30 : s.len == 3 ? 14 : s.len == 4 ? 5 : s.len == 5 ? 1 : 0;
    if (s.len > 13 || !T[s.len].n) return 1e9;
    sol += lnN[s.len];
    int st = s.dir ? W : 1;
    for (int i = 0; i < s.len; i++) used[s.start + i * st]++;
    if (s.len == pl) pf = 1;
  }
  for (int x = 0; x < W * H; x++) {
    if (h.kind[x] == 0) {
      if (used[x] == 2)
        sol -= 2.45;
      else
        c += used[x] ? 14 : 60;
    }
    if (h.kind[x] == 1 && x) {
      int r = x / W, q = x % W;
      bool R = q + 2 < W && h.kind[x + 1] == 0 && h.kind[x + 2] == 0,
           D = r + 2 < H && h.kind[x + W] == 0 && h.kind[x + 2 * W] == 0;
      if (!R && !D) c += 30;
      c += noise[x];
      if (!frame(r, q)) {
        if (q + 1 < W && h.kind[x + 1] == 1) c += 5;
        if (r + 1 < H && h.kind[x + W] == 1) c += 5;
      }
    }
  }
  int mx = 0;
  for (auto& s : h.s) mx = max(mx, s.len);
  if (mx < LG) c += 20 * (LG - mx);
  if (!pf) c += 60;
  return c + max(0.0, EASE - sol) * 1.5;
}
struct Fill {
  Shape& h;
  int n;
  vector<vector<u64>> dom;
  vector<u32> cl;
  vector<array<int, 2>> cs;
  vector<int> ch;
  long steps = 0, maxs;
  double alpha;
  double bound = 1e9;
  Fill(Shape& h_, long ms, double a) : h(h_), n(h_.s.size()), maxs(ms), alpha(a) {
    cl.assign(W * H, (1u << L) - 1);
    cs.assign(W * H, {-1, -1});
    ch.assign(n, -1);
    dom.resize(n);
    for (int i = 0; i < n; i++) {
      auto& s = h.s[i];
      auto& t = T[s.len];
      dom[i].assign(t.k, ~0ull);
      if (t.n & 63) dom[i][t.k - 1] = (1ull << (t.n & 63)) - 1;
      for (int p = 0; p < s.len; p++) cs[cell(i, p)][s.dir] = i;
    }
  }
  int cell(int i, int p) { return h.s[i].start + p * (h.s[i].dir ? W : 1); }
  bool narrow(vector<int> q) {
    vector<char> in(n, 0);
    for (int x : q) in[x] = 1;
    static thread_local vector<u64> f;
    for (size_t qi = 0; qi < q.size(); qi++) {
      int i = q[qi];
      in[i] = 0;
      auto& t = T[h.s[i].len];
      auto& d = dom[i];
      int K = t.k;
      f.resize(K);
      for (int p = 0; p < h.s[i].len; p++) {
        u32 a = cl[cell(i, p)];
        if (a == (1u << L) - 1) continue;
        fill(f.begin(), f.end(), 0);
        for (u32 r = a; r; r &= r - 1) {
          u64* m = t.mask(p, __builtin_ctz(r));
          for (int k = 0; k < K; k++) f[k] |= m[k];
        }
        for (int k = 0; k < K; k++) d[k] &= f[k];
      }
      u64 any = 0;
      for (int k = 0; k < K; k++) any |= d[k];
      if (!any) return false;
      for (int p = 0; p < h.s[i].len; p++) {
        int c = cell(i, p);
        u32 a = 0;
        for (u32 r = cl[c]; r; r &= r - 1) {
          int l = __builtin_ctz(r);
          u64* m = t.mask(p, l);
          for (int k = 0; k < K; k++)
            if (d[k] & m[k]) {
              a |= 1u << l;
              break;
            }
        }
        if (a != cl[c]) {
          cl[c] = a;
          int o = cs[c][!h.s[i].dir];
          if (o >= 0 && !in[o]) {
            in[o] = 1;
            q.push_back(o);
          }
        }
      }
    }
    return true;
  }
  int cnt(int i) {
    int c = 0;
    for (u64 x : dom[i]) c += __builtin_popcountll(x);
    return c;
  }
  bool search(double sofar) {
    int b = -1;
    double bs = 1e18;
    for (int i = 0; i < n; i++)
      if (ch[i] < 0) {
        double c = log(cnt(i) + 0.0) / (1 + 0.12 * h.s[i].len);
        if (c < bs) {
          bs = c;
          b = i;
        }
      }
    if (b < 0) return true;
    auto& t = T[h.s[b].len];
    int len = h.s[b].len;
    // letter support of crossing slots
    vector<array<float, 31>> sup(len);
    for (int p = 0; p < len; p++) {
      int o = cs[cell(b, p)][!h.s[b].dir];
      if (o < 0 || ch[o] >= 0) {
        sup[p].fill(0);
        continue;
      }
      int op = h.s[b].dir ? cell(b, p) - h.s[o].start : (cell(b, p) - h.s[o].start) / W;
      auto& to = T[h.s[o].len];
      for (int l = 0; l < L; l++) {
        int c = 0;
        if (cl[cell(b, p)] >> l & 1) {
          u64* m = to.mask(op, l);
          for (int k = 0; k < to.k; k++) c += __builtin_popcountll(m[k] & dom[o][k]);
        }
        sup[p][l] = c ? log(c) : -50;
      }
    }
    vector<pair<double, int>> v;
    for (int k = 0; k < t.k; k++)
      for (u64 x = dom[b][k]; x; x &= x - 1) {
        int w = k * 64 + __builtin_ctzll(x);
        double s = alpha * t.c[w] + 1.5 * U();
        for (int p = 0; p < len; p++) s -= sup[p][t.w[w][p]];
        v.push_back({s, w});
      }
    int K = min<int>(v.size(), 6);
    partial_sort(v.begin(), v.begin() + K, v.end());
    for (int z = 0; z < K; z++) {
      int w = v[z].second;
      if (sofar + t.c[w] >= bound) continue;
      if (++steps > maxs) return false;
      auto sd = dom;
      auto sc = cl;
      ch[b] = w;
      fill(dom[b].begin(), dom[b].end(), 0);
      dom[b][w / 64] = 1ull << (w % 64);
      vector<int> q{b};
      for (int o = 0; o < n; o++)
        if (o != b && ch[o] < 0 && h.s[o].len == len && (dom[o][w / 64] >> (w % 64) & 1)) {
          dom[o][w / 64] &= ~(1ull << (w % 64));
          q.push_back(o);
        }
      if (narrow(q) && search(sofar + t.c[w])) return true;
      dom = sd;
      cl = sc;
      ch[b] = -1;
      if (steps > maxs) return false;
    }
    return false;
  }
};
double pen(Shape& h) {
  double l = 0, f = 0;
  for (auto& s : h.s) {
    l += s.len;
    f += s.len == 3 ? 1.0 : 0;
  }
  return 5 - l / h.s.size() + f * 0.08;
}
double total(Shape& h, vector<int>& ch) {
  double c = 0;
  for (size_t i = 0; i < ch.size(); i++) c += T[h.s[i].len].c[ch[i]];
  return c;
}
int main(int a, char** v) {
  string pool, word, out, init;
  double secs = 60;
  u64 seed = 1;
  double alpha = 0.6;
  for (int i = 1; i + 1 < a; i += 2) {
    string o = v[i], x = v[i + 1];
    if (o == "-p") pool = x;
    if (o == "-w") word = x;
    if (o == "-t") secs = stod(x);
    if (o == "-s") seed = stoull(x);
    if (o == "-b") B = stoi(x);
    if (o == "-e") EASE = stod(x);
    if (o == "-W") W = stoi(x);
    if (o == "-H") H = stoi(x);
    if (o == "-a") alpha = stod(x);
    if (o == "-l") LG = stoi(x);
    if (o == "-pw") PW = stoi(x);
    if (o == "-ph") PH = stoi(x);
    if (o == "-o") out = x;
    if (o == "-i") init = x;
  }
  rng.seed(seed);
  for (int i = 0; i < L; i++) LI[AL[i]] = i;
  auto pw = dec(word);
  int pl = pw.size();
  ifstream f(pool);
  string w;
  double c;
  auto add = [&](vector<int> d, double c) {
    int n = d.size();
    if (n < 2 || n > 13) return;
    array<signed char, 14> x{};
    for (int i = 0; i < n; i++) x[i] = d[i];
    T[n].w.push_back(x);
    T[n].c.push_back(c);
  };
  add(pw, 0);
  while (f >> w >> c)
    if (w != word) add(dec(w), c);
  for (int n = 2; n < 14; n++) {
    auto& t = T[n];
    t.n = t.w.size();
    t.k = (t.n + 63) / 64;
    t.m.assign((size_t)n * L * t.k, 0);
    for (int i = 0; i < t.n; i++)
      for (int p = 0; p < n; p++) t.mask(p, t.w[i][p])[i / 64] |= 1ull << (i % 64);
    lnN[n] = t.n ? log(t.n) : -20;
  }
  auto t0 = chrono::steady_clock::now();
  auto el = [&] { return chrono::duration<double>(chrono::steady_clock::now() - t0).count(); };
  vector<vector<int>> g0;
  if (!init.empty()) {
    ifstream gi(init);
    string l;
    while (gi >> l) {
      vector<int> r;
      for (size_t i = 0; i < l.size();) {
        if (l[i] == '#' || l[i] == '.') {
          r.push_back(-1);
          i++;
        } else if (l[i] == '*') {
          r.push_back(-2);
          i++;
        } else {
          r.push_back(LI[l.substr(i, 2)]);
          i += 2;
        }
      }
      g0.push_back(r);
    }
  }
  vector<int> in;
  for (int r = 0; r < H; r++)
    for (int q = 0; q < W; q++)
      if (!frame(r, q) && !(r < PH && q >= W - PW)) in.push_back(r * W + q);
  double best = 1e9;
  int shapes = 0, fills = 0;
  double sc0 = 1e9;
  while (el() < secs) {
    shapes++;
    for (int x = 0; x < W * H; x++) noise[x] = frame(x / W, x % W) ? 0 : U() < 0.35 ? 12 * U() : 0;
    Shape h;
    h.kind.assign(W * H, 0);
    if (!g0.empty()) {
      for (int x = 0; x < W * H; x++) {
        int v = g0[x / W][x % W];
        h.kind[x] = v == -1 ? 1 : v == -2 ? 2 : 0;
      }
    } else {
      for (int x = 0; x < W * H; x++) {
        int r = x / W, q = x % W;
        h.kind[x] = (r < PH && q >= W - PW) ? 2 : frame(r, q) ? 1 : 0;
      }
      vector<int> bl;
      auto pool = in;
      shuffle(pool.begin(), pool.end(), rng);
      for (int i = 0; i < B; i++) {
        bl.push_back(pool[i]);
        h.kind[pool[i]] = 1;
      }
      double now = cost(h, pl);
      int N = 12000;
      for (int s = 0; s < N; s++) {
        double heat = 6 * (1 - (double)s / N) + 0.05;
        int i = rng() % B, to = in[rng() % in.size()];
        if (h.kind[to]) continue;
        h.kind[bl[i]] = 0;
        h.kind[to] = 1;
        double nx = cost(h, pl);
        if (nx <= now || U() < exp((now - nx) / heat)) {
          now = nx;
          bl[i] = to;
        } else {
          h.kind[to] = 0;
          h.kind[bl[i]] = 1;
        }
      }
      sc0 = min(sc0, now);
      if (now > sc0 + 40) continue;
    }
    slots(h);
    vector<int> tg;
    for (int i = 0; i < (int)h.s.size(); i++)
      if (h.s[i].len == pl) tg.push_back(i);
    shuffle(tg.begin(), tg.end(), rng);
    for (int gg = 0; gg < (g0.empty() ? 8 : 1) * min<int>(2, tg.size()) && el() < secs; gg++) {
      int g = gg % min<int>(2, tg.size());
      Fill F(h, 300, alpha);
      auto& d = F.dom[tg[g]];
      fill(d.begin(), d.end(), 0);
      d[0] = 1;
      F.ch[tg[g]] = 0;
      vector<int> q;
      for (int i = 0; i < F.n; i++) {
        if (i != tg[g] && h.s[i].len == pl) F.dom[i][0] &= ~1ull;
        q.push_back(i);
      }
      if (!g0.empty()) {
        bool ok = true;
        for (int i = 0; i < F.n; i++) {
          auto& t = T[h.s[i].len];
          int wi = -1;
          for (int k = 0; k < t.n && wi < 0; k++) {
            bool e = true;
            for (int p = 0; p < h.s[i].len; p++)
              if (t.w[k][p] != g0[F.cell(i, p) / W][F.cell(i, p) % W]) {
                e = false;
                break;
              }
            if (e) wi = k;
          }
          F.ch[i] = wi;
          if (wi < 0) ok = false;
        }
        if (!ok || F.ch[tg[g]] != 0) {
          if (!ok) fprintf(stderr, "unknown word\n");
          continue;
        }
      } else if (!F.narrow(q) || !F.search(0))
        continue;
      fills++;
      auto ch = F.ch;
      double cur = total(h, ch);
      double first = cur;
      // improve: free a neighbourhood and refill it cheaper
      int n = F.n, bad = 0;
      int maxbad = g0.empty() ? 200 : 3000;
      for (; el() < secs + 30;) {
        if (bad >= maxbad) {
          if (g0.empty() && maxbad == 200 && cur / n + pen(h) < best + 0.12)
            maxbad = 2500;
          else
            break;
        }
        vector<char> fr(n, 0);
        int s0;
        do s0 = rng() % n;
        while (s0 == tg[g] || U() > 0.15 + T[h.s[s0].len].c[ch[s0]] / 4);
        fr[s0] = 1;
        int k = 4 + rng() % (g0.empty() ? 9 : 18);
        vector<int> fl{s0};
        while ((int)fl.size() < k) {
          int s = fl[rng() % fl.size()];
          int p = rng() % h.s[s].len;
          Fill* FF = &F;
          int o = FF->cs[FF->cell(s, p)][!h.s[s].dir];
          if (o < 0 || fr[o] || o == tg[g]) {
            if (U() < 0.1) break;
            continue;
          }
          fr[o] = 1;
          fl.push_back(o);
        }
        Fill G(h, 60, alpha * 3);
        double keep = 0;
        vector<int> q;
        for (int i = 0; i < n; i++) {
          q.push_back(i);
          if (!fr[i]) {
            G.ch[i] = ch[i];
            fill(G.dom[i].begin(), G.dom[i].end(), 0);
            G.dom[i][ch[i] / 64] = 1ull << (ch[i] % 64);
            keep += T[h.s[i].len].c[ch[i]];
          }
        }
        for (int i = 0; i < n; i++)
          if (fr[i])
            for (int j = 0; j < n; j++)
              if (!fr[j] && h.s[j].len == h.s[i].len) G.dom[i][ch[j] / 64] &= ~(1ull << (ch[j] % 64));
        G.bound = cur - 0.01;
        if (G.narrow(q) && G.search(keep)) {
          ch = G.ch;
          double nc = total(h, ch);
          if (nc < cur - 0.01) {
            cur = nc;
            bad = 0;
          }
        } else
          bad++;
      }
      int sh = 0;
      for (auto& s : h.s) sh += s.len == 3;
      double sc = cur / n + pen(h);
      if (sc < best) {
        best = sc;
        string o;
        vector<string> g2(W * H);
        for (int x = 0; x < W * H; x++) g2[x] = x == 0 ? "." : h.kind[x] == 1 ? "#" : h.kind[x] == 2 ? "*" : "?";
        for (int i = 0; i < n; i++)
          for (int p = 0; p < h.s[i].len; p++) g2[F.cell(i, p)] = AL[T[h.s[i].len].w[ch[i]][p]];
        for (int x = 0; x < W * H; x++) {
          o += g2[x];
          if (x % W == W - 1) o += "\n";
        }
        printf(
            "%.0fs score %.2f (first %.2f) n=%d threes=%d avg %.2f\n%s", el(), sc, first / n, n, sh,
            [&] {
              double l = 0;
              for (auto& s : h.s) l += s.len;
              return l / n;
            }(),
            o.c_str());
        for (int i = 0; i < n; i++) {
          for (int p = 0; p < h.s[i].len; p++) printf("%s", AL[T[h.s[i].len].w[ch[i]][p]]);
          printf(":%.1f ", T[h.s[i].len].c[ch[i]]);
        }
        puts("\n");
        fflush(stdout);
        if (!out.empty()) {
          ofstream(out) << o;
        }
      }
    }
  }
  fprintf(stderr, "%d shapes best %.1f, %d fills\n", shapes, sc0, fills);
}
