package apk

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"encoding/xml"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"sync"

	"github.com/avast/apkparser"
	"github.com/avast/apkverifier"
)

const Limit = 128 << 20

var Invalid = errors.New("invalid APK")
var Older = errors.New("version already published")
var TooBig = errors.New("APK too large")
var version = regexp.MustCompile("^[0-9]+([.][0-9]+){1,3}$")

type Release struct {
	Client  string `json:"client"`
	Version string `json:"version" xml:"versionName,attr"`
	Code    int32  `json:"code" xml:"versionCode,attr"`
	Package string `json:"package" xml:"package,attr"`
	SHA     string `json:"sha256"`
}

type Repository struct {
	Dir, Certificate string
	mu               sync.Mutex
}

func inspect(path, certificate string) (Release, error) {
	var r Release
	result, err := apkverifier.Verify(path, nil)
	if err != nil || result.SigningSchemeId < 2 || len(result.SignerCerts) != 1 || len(result.SignerCerts[0]) == 0 {
		return r, Invalid
	}
	if fmt.Sprintf("%x", sha256.Sum256(result.SignerCerts[0][0].Raw)) != certificate {
		return r, Invalid
	}
	z, err := zip.OpenReader(path)
	if err != nil {
		return r, Invalid
	}
	defer z.Close()
	f, err := z.Open("AndroidManifest.xml")
	if err != nil {
		return r, Invalid
	}
	defer f.Close()
	var buf bytes.Buffer
	if apkparser.ParseManifest(io.LimitReader(f, 2<<20), xml.NewEncoder(&buf), nil) != nil ||
		xml.Unmarshal(buf.Bytes(), &r) != nil || r.Code <= 0 || !version.MatchString(r.Version) {
		return r, Invalid
	}
	switch r.Package {
	case "com.monkeydog.dinosaur.tv":
		r.Client = "tv"
	case "com.monkeydog.dinosaur.mobile":
		r.Client = "mobile"
	default:
		return r, Invalid
	}
	return r, nil
}

func (repo *Repository) latest(client string) (Release, error) {
	var r Release
	if client != "mobile" && client != "tv" {
		return r, Invalid
	}
	data, err := os.ReadFile(filepath.Join(repo.Dir, client+".json"))
	if errors.Is(err, os.ErrNotExist) {
		return Release{Client: client}, nil
	}
	if err != nil {
		return r, err
	}
	err = json.Unmarshal(data, &r)
	return r, err
}

func (repo *Repository) Get(client string, download bool) (Release, *os.File, error) {
	repo.mu.Lock()
	defer repo.mu.Unlock()
	r, err := repo.latest(client)
	if err != nil || !download || r.Code == 0 {
		return r, nil, err
	}
	f, err := os.Open(filepath.Join(repo.Dir, r.SHA+".apk"))
	return r, f, err
}

func (repo *Repository) Publish(input io.Reader) (Release, error) {
	var r Release
	if err := os.MkdirAll(repo.Dir, 0700); err != nil {
		return r, err
	}
	f, err := os.CreateTemp(repo.Dir, "upload-*")
	if err != nil {
		return r, err
	}
	defer os.Remove(f.Name())
	hash := sha256.New()
	size, err := io.Copy(io.MultiWriter(f, hash), io.LimitReader(input, Limit+1))
	closeErr := f.Close()
	if err != nil {
		return r, err
	}
	if closeErr != nil {
		return r, closeErr
	}
	if size > Limit {
		return r, TooBig
	}
	r, err = inspect(f.Name(), repo.Certificate)
	if err != nil {
		return r, err
	}
	r.SHA = fmt.Sprintf("%x", hash.Sum(nil))
	repo.mu.Lock()
	defer repo.mu.Unlock()
	old, err := repo.latest(r.Client)
	if err != nil {
		return r, err
	}
	if old.Code >= r.Code && old.SHA != r.SHA {
		return r, Older
	}
	file := filepath.Join(repo.Dir, r.SHA+".apk")
	if err = os.Rename(f.Name(), file); err != nil {
		return r, err
	}
	data, err := json.Marshal(r)
	if err != nil {
		return r, err
	}
	target := filepath.Join(repo.Dir, r.Client+".json")
	if err = os.WriteFile(target+".tmp", data, 0600); err == nil {
		err = os.Rename(target+".tmp", target)
	}
	if err != nil {
		if old.SHA != r.SHA {
			os.Remove(file)
		}
		return r, err
	}
	if old.SHA != "" && old.SHA != r.SHA {
		os.Remove(filepath.Join(repo.Dir, old.SHA+".apk"))
	}
	return r, nil
}
