// A narrow Docker client for Alloy. Never pass through request headers, bodies,
// paths or arbitrary query strings to the host daemon.
package main

import (
    "context"
    "encoding/json"
    "errors"
    "io"
    "log"
    "net"
    "net/http"
    "net/url"
    "os"
    "regexp"
    "strings"
    "time"
)

const projectLabel = "com.docker.compose.project"

var (
    version = regexp.MustCompile("^/v1[.][0-9]+/")
    container = regexp.MustCompile("^/containers/([a-f0-9]{64})/(json|logs)$")
    project = os.Getenv("PROJECT")
    docker = &http.Client{
        Transport: &http.Transport{
            DialContext: func(ctx context.Context, _, _ string) (net.Conn, error) {
                return (&net.Dialer{Timeout: 3*time.Second}).DialContext(ctx, "unix", "/var/run/docker.sock")
            },
            ResponseHeaderTimeout: 10*time.Second,
        },
        CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
    }
)

type object = map[string]any

func pick(src object, keys ...string) object {
    out := object{}
    for _, k := range keys {
        if v, ok := src[k]; ok { out[k] = v }
    }
    return out
}

func fields(src object, key string) object {
    obj, _ := src[key].(object)
    return obj
}

func labels(src object) object {
    return pick(fields(src,"Labels"), projectLabel, "com.docker.compose.service")
}

func get(ctx context.Context, path string) (*http.Response, error) {
    req, err := http.NewRequestWithContext(ctx, "GET", "http://localhost"+path, nil)
    if err != nil { return nil,err }
    return docker.Do(req)
}

func read(ctx context.Context, path string, dst any) bool {
    res, err := get(ctx,path)
    if err != nil { return false }
    defer res.Body.Close()
    if res.StatusCode != 200 { return false }
    dec := json.NewDecoder(io.LimitReader(res.Body,16<<20))
    dec.UseNumber()
    return dec.Decode(dst)==nil
}

func metadata(ctx context.Context, path string) any {
    var data object
    switch path {
    case "/version":
        if read(ctx,path,&data) { return pick(data,"Version","ApiVersion","MinAPIVersion","Os","Arch") }
    case "/info":
        if read(ctx,path,&data) { return pick(data,"ServerVersion","DockerRootDir","Driver","CgroupDriver","CgroupVersion","NCPU","MemTotal","OperatingSystem","KernelVersion") }
    case "/containers/json", "/networks":
        var list []object
        if !read(ctx,path,&list) { return nil }
        out := []object{}
        for _, item := range list {
            if labels(item)[projectLabel] != project { continue }
            row := pick(item,"Id","Name","Names","Image","Ports","State","Driver","Scope","Internal","Ingress")
            row["Labels"] = labels(item)
            row["NetworkSettings"] = pick(fields(item,"NetworkSettings"),"Networks")
            out = append(out,row)
        }
        return out
    }
    return nil
}

func serve(w http.ResponseWriter, r *http.Request) {
    path := version.ReplaceAllString(r.URL.Path,"/")
    if (r.Method!="GET" && !(r.Method=="HEAD" && path=="/_ping")) || r.URL.RawPath!="" {
        w.WriteHeader(403)
        return
    }
    ctx,cancel:=context.WithTimeout(r.Context(),15*time.Second)
    defer cancel()
    if path=="/_ping" {
        res,err:=get(ctx,path)
        if err!=nil { w.WriteHeader(502); return }
        defer res.Body.Close()
        w.Header().Set("API-Version",res.Header.Get("API-Version"))
        w.Header().Set("OSType","linux")
        w.WriteHeader(res.StatusCode)
        io.WriteString(w,"OK")
        return
    }
    w.Header().Set("Content-Type","application/json")
    match:=container.FindStringSubmatch(path)
    if match==nil {
        result:=metadata(ctx,path)
        if result==nil { w.WriteHeader(403); return }
        json.NewEncoder(w).Encode(result)
        return
    }
    var data object
    if !read(ctx,"/containers/"+match[1]+"/json",&data) || labels(fields(data,"Config"))[projectLabel]!=project {
        w.WriteHeader(404)
        return
    }
    if match[2]=="json" {
        row:=pick(data,"Id","Name","Created","Image","Driver","RestartCount")
        cfg:=pick(fields(data,"Config"),"Image","Tty")
        cfg["Labels"]=labels(fields(data,"Config"))
        row["Config"]=cfg
        row["State"]=pick(fields(data,"State"),"Pid","Status","Running","StartedAt","FinishedAt")
        row["HostConfig"]=pick(fields(data,"HostConfig"),"Memory","MemorySwap","CpuShares","CpuPeriod","CpuQuota","CpusetCpus","NetworkMode","CgroupParent")
        row["NetworkSettings"]=pick(fields(data,"NetworkSettings"),"Networks","IPAddress")
        json.NewEncoder(w).Encode(row)
        return
    }
    q:=url.Values{}
    for _,key:= range []string{"stdout","stderr","since","until","follow","timestamps","tail"} {
        if v:=r.URL.Query().Get(key);v!="" { q.Set(key,v) }
    }
    res,err:=get(r.Context(),path+"?"+q.Encode())
    if err!=nil { w.WriteHeader(502); return }
    defer res.Body.Close()
    if res.StatusCode!=200 { w.WriteHeader(res.StatusCode); return }
    w.Header().Set("Content-Type",res.Header.Get("Content-Type"))
    flush:=http.NewResponseController(w)
    flush.Flush()
    buf:=make([]byte,32<<10)
    for {
        n,err:=res.Body.Read(buf)
        if n>0 {
            if _,e:=w.Write(buf[:n]);e!=nil || flush.Flush()!=nil { return }
        }
        if err!=nil { return }
    }
}

func main() {
    if project=="" || strings.TrimSpace(project)!=project { log.Fatal("missing Compose project") }
    const socket="/export/docker.sock"
    if err:=os.Remove(socket); err!=nil && !errors.Is(err,os.ErrNotExist) { log.Fatal(err) }
    listener,err:=net.Listen("unix",socket)
    if err!=nil { log.Fatal(err) }
    server:=http.Server{Handler:http.HandlerFunc(serve),ReadHeaderTimeout:5*time.Second,IdleTimeout:60*time.Second,MaxHeaderBytes:8192}
    log.Fatal(server.Serve(listener))
}
