FROM golang:1.27.5-alpine AS build
RUN apk upgrade --no-cache
WORKDIR /src
COPY main.go .
RUN CGO_ENABLED=0 go build -trimpath -o /monitor main.go

FROM scratch
COPY --from=build /monitor /monitor
ENTRYPOINT ["/monitor"]
